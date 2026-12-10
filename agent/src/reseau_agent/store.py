import json
from datetime import datetime, timedelta

from reseau_agent.models import CheckResult, EntityState, SpeedSample
from reseau_agent.schema import OUTAGE_COMPONENTS, connect, ensure_schema
from reseau_agent.timeutil import from_iso, to_iso

RESTART_GAP = timedelta(minutes=3)  # a longer silence means the agent was stopped (or the PC asleep)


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
        if entities is not None:
            raise NotImplementedError("entities are handled from Task 3")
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

    def purge_older_than(self, cutoff: datetime) -> int:
        """Placeholder, replaced by Store.purge in Task 6: deletes nothing."""
        return 0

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
