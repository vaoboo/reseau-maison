import json
from dataclasses import dataclass
from datetime import datetime, timedelta

from reseau_agent.models import CheckResult, EntityState, SpeedSample
from reseau_agent.schema import OUTAGE_COMPONENTS, connect, ensure_schema
from reseau_agent.timeutil import from_iso, to_iso

RESTART_GAP = timedelta(minutes=3)  # a longer silence means the agent was stopped (or the PC asleep)


def _since(last_changed: str | None, now: datetime) -> str | None:
    """Home Assistant's last_changed as a stored timestamp; None when absent, unreadable or after `now`."""
    if not last_changed:
        return None
    try:
        t = from_iso(last_changed)
    except ValueError:
        return None
    return to_iso(t) if t <= now else None


@dataclass(frozen=True)
class PurgeReport:
    entity_outages: int
    component_outages: int
    speed_samples: int
    observation_periods: int
    entities: int


class Store:
    def __init__(self, path: str) -> None:
        self.conn = connect(path)
        ensure_schema(self.conn)

    def start_observation(self, now: datetime) -> None:
        with self.conn:
            self._observe(now)

    def record_cycle(self, now: datetime, results: list[CheckResult],
                     speed: SpeedSample | None = None,
                     entities: list[EntityState] | None = None) -> None:
        """Write one whole cycle in a single transaction: any failure rolls everything back."""
        with self.conn:
            self._observe(now)
            for r in results:
                self._upsert_status(r)
                if r.component in OUTAGE_COMPONENTS:
                    self._update_component_outage(r)
            if speed is not None:
                self.conn.execute(
                    "INSERT OR IGNORE INTO speed_samples "
                    "(sampled_at, rate_down_mbps, rate_up_mbps, line_down_mbps, line_up_mbps) VALUES (?,?,?,?,?)",
                    (to_iso(speed.sampled_at), speed.rate_down_mbps, speed.rate_up_mbps,
                     speed.line_down_mbps, speed.line_up_mbps),
                )
            if entities is not None:
                self._record_entities(now, entities)
            self.conn.execute(
                "UPDATE observation_periods SET last_seen_at = ? "
                "WHERE id = (SELECT MAX(id) FROM observation_periods)",
                (to_iso(now),),
            )

    def _observe(self, now: datetime) -> None:
        """Single place for the restart logic (start-up and mid-run sleep): continue the current period if
        it was seen within RESTART_GAP before `now`, otherwise close it and every open outage at its last_seen_at
        ('agent_stopped') and open a new period at `now`. Runs inside the caller's transaction."""
        row = self.conn.execute(
            "SELECT last_seen_at FROM observation_periods ORDER BY id DESC LIMIT 1").fetchone()
        if row is not None and timedelta(0) <= now - from_iso(row[0]) <= RESTART_GAP:
            return
        if row is not None:
            # Silence over RESTART_GAP, or clock gone backwards (last_seen_at in the future): both are a break.
            # Nothing is ever closed after `now`, nor before the period/outage start.
            at = min(row[0], to_iso(now))
            self.conn.execute(
                "UPDATE observation_periods SET last_seen_at = MAX(started_at, ?) "
                "WHERE id = (SELECT MAX(id) FROM observation_periods)", (at,))
            self._close_open_outages(at, "agent_stopped")
        self.conn.execute(
            "INSERT INTO observation_periods (started_at, last_seen_at) VALUES (?, ?)",
            (to_iso(now), to_iso(now)),
        )

    def _close_open_outages(self, at: str, reason: str) -> None:
        # MAX(started_at, at): an outage is never closed before it started.
        for table in ("component_outages", "entity_outages"):
            self.conn.execute(
                f"UPDATE {table} SET ended_at = MAX(started_at, ?), end_reason = ? WHERE ended_at IS NULL",
                (at, reason),
            )

    def _record_entities(self, now: datetime, entities: list[EntityState]) -> None:
        """Home Assistant answered: `entities` is the full (already filtered) list. An entity is in outage only
        when its state is exactly "unavailable"; an open outage of an entity absent from the list is closed
        'entity_removed'. Runs inside the caller's transaction."""
        at = to_iso(now)
        by_id = {e.entity_id: e for e in entities}
        self.conn.executemany(
            "INSERT INTO entities (entity_id, friendly_name, domain, first_seen_at, last_seen_at) "
            "VALUES (?,?,?,?,?) ON CONFLICT(entity_id) DO UPDATE SET friendly_name = excluded.friendly_name, "
            "domain = excluded.domain, last_seen_at = excluded.last_seen_at",
            [(e.entity_id, e.friendly_name, e.domain, at, at) for e in by_id.values()],
        )
        open_ids = {r[0] for r in self.conn.execute(
            "SELECT entity_id FROM entity_outages WHERE ended_at IS NULL")}
        unavailable = {i for i, e in by_id.items() if e.state == "unavailable"}
        to_close = [(("recovered" if i in by_id else "entity_removed"), i)
                    for i in open_ids if i not in unavailable]
        self.conn.executemany(
            "UPDATE entity_outages SET ended_at = MAX(started_at, ?), end_reason = ? "
            "WHERE entity_id = ? AND ended_at IS NULL", [(at, reason, i) for reason, i in to_close])
        for i in sorted(unavailable - open_ids):
            self._open_entity_outage(i, _since(by_id[i].last_changed, now), at)

    def _open_entity_outage(self, entity_id: str, since: str | None, at: str) -> None:
        """V3.2-21: an entity found unavailable. Its outage starts at Home Assistant's last_changed (`since`,
        None if unknown) rather than at this cycle: if the entity has not changed state since its previous outage
        was closed by an agent stop, that outage goes on (reopened); otherwise a new one starts at `since`, never
        before the previous outage's end, or at `at` when `since` is unknown."""
        prev = self.conn.execute(
            "SELECT id, ended_at, end_reason FROM entity_outages WHERE entity_id = ? ORDER BY id DESC LIMIT 1",
            (entity_id,)).fetchone()
        if since is not None and prev is not None and prev[2] == "agent_stopped" and since <= prev[1]:
            self.conn.execute(
                "UPDATE entity_outages SET ended_at = NULL, end_reason = NULL WHERE id = ?", (prev[0],))
            return
        start = since or at
        if prev is not None and prev[1] is not None and start < prev[1]:
            start = prev[1]
        self.conn.execute("INSERT INTO entity_outages (entity_id, started_at) VALUES (?, ?)", (entity_id, start))

    def _upsert_status(self, r: CheckResult) -> None:
        self.conn.execute(
            "INSERT INTO current_status (component, ok, detail, metrics_json, checked_at) VALUES (?,?,?,?,?) "
            "ON CONFLICT(component) DO UPDATE SET ok = excluded.ok, detail = excluded.detail, "
            "metrics_json = excluded.metrics_json, checked_at = excluded.checked_at",
            (r.component, int(r.ok), r.detail, json.dumps(r.metrics), to_iso(r.checked_at)),
        )

    def _update_component_outage(self, r: CheckResult) -> None:
        at = to_iso(r.checked_at)
        is_open = self.conn.execute(
            "SELECT 1 FROM component_outages WHERE component = ? AND ended_at IS NULL", (r.component,)
        ).fetchone() is not None
        if not r.ok and not is_open:
            self.conn.execute(
                "INSERT INTO component_outages (component, started_at) VALUES (?, ?)", (r.component, at))
        elif r.ok and is_open:
            self.conn.execute(
                "UPDATE component_outages SET ended_at = MAX(started_at, ?), end_reason = 'recovered' "
                "WHERE component = ? AND ended_at IS NULL",
                (at, r.component),
            )

    def latest(self) -> dict[str, CheckResult]:
        rows = self.conn.execute(
            "SELECT component, ok, detail, metrics_json, checked_at FROM current_status ORDER BY rowid"
        ).fetchall()
        return {
            comp: CheckResult(comp, bool(ok), detail, json.loads(mj), from_iso(at))
            for comp, ok, detail, mj, at in rows
        }

    def purge(self, limit: datetime) -> PurgeReport:
        """Delete data older than `limit`, in one transaction, in foreign-key order (outages before entities).
        Only closed outages ended before the limit go (straddling ones are kept whole, open ones never);
        the latest observation period is never deleted. components, current_status and kv are untouched."""
        lim = to_iso(limit)
        with self.conn:
            counts = [
                self.conn.execute("DELETE FROM entity_outages WHERE ended_at IS NOT NULL AND ended_at < ?",
                                  (lim,)).rowcount,
                self.conn.execute("DELETE FROM component_outages WHERE ended_at IS NOT NULL AND ended_at < ?",
                                  (lim,)).rowcount,
                self.conn.execute("DELETE FROM speed_samples WHERE sampled_at < ?", (lim,)).rowcount,
                self.conn.execute(
                    "DELETE FROM observation_periods WHERE last_seen_at < ? "
                    "AND id != (SELECT MAX(id) FROM observation_periods)", (lim,)).rowcount,
                self.conn.execute(
                    "DELETE FROM entities WHERE last_seen_at < ? "
                    "AND NOT EXISTS (SELECT 1 FROM entity_outages o WHERE o.entity_id = entities.entity_id)",
                    (lim,)).rowcount,
            ]
        return PurgeReport(*counts)

    def get_kv(self, key: str) -> str | None:
        row = self.conn.execute("SELECT value FROM kv WHERE key = ?", (key,)).fetchone()
        return row[0] if row else None

    def set_kv(self, key: str, value: str) -> None:
        with self.conn:
            self.conn.execute(
                "INSERT INTO kv (key, value) VALUES (?, ?) "
                "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                (key, value),
            )
