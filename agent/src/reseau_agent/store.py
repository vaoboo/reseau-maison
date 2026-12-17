import json
import sqlite3
from dataclasses import dataclass
from datetime import datetime, timedelta

from reseau_agent.models import CheckResult, EntityState, NetworkSnapshot, SpeedSample
from reseau_agent.schema import OUTAGE_COMPONENTS, STATIC_COMPONENTS, connect, ensure_schema
from reseau_agent.timeutil import from_iso, to_iso

RESTART_GAP = timedelta(minutes=3)  # a longer silence means the agent was stopped (or the PC asleep)
NETWORK_ABSENT_AFTER = timedelta(days=7)
NETWORK_STATE_KEY = "network_state"
# VAO-76 : une clé kv par appareil Android ("followed:<device_id>"), valeur = liste JSON triée d'entity_id.
FOLLOWED_PREFIX = "followed:"
# VAO-90 : IP et personnalisation réseau en kv, par MAC (jamais dans network_devices, schéma verrouillé).
NET_IP_PREFIX = "net_ip:"
NET_PROFILE_PREFIX = "net_profile:"
PROFILE_FIELDS = ("custom_name", "icon", "room", "custom_link")


def _followed_key(device_id: str) -> str:
    return FOLLOWED_PREFIX + device_id


def _read_followed(raw: str | None) -> list[str]:
    """Liste JSON d'entity_id, tolérante à une valeur absente ou illisible."""
    if not raw:
        return []
    try:
        data = json.loads(raw)
    except ValueError:
        return []
    if not isinstance(data, list):
        return []
    return sorted({v for v in data if isinstance(v, str) and v})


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
    network_devices: int = 0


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

    def _ensure_component(self, code: str, label: str) -> None:
        self.conn.execute(
            "INSERT INTO components (code, label) VALUES (?, ?) "
            "ON CONFLICT(code) DO UPDATE SET label = excluded.label",
            (code, label),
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

    def record_components(self, now: datetime, results: list[CheckResult], known_prefix: str | None = None,
                          removed_reason: str = "device_removed") -> None:
        """Upsert dynamic components (Meross/HA/network) and manage their outages.

        When known_prefix is given, any existing current_status with that prefix not present in
        results is considered removed: its open outage is closed with removed_reason and its
        current_status row is deleted.
        """
        with self.conn:
            self._record_components_rows(now, results, known_prefix, removed_reason)

    def _record_components_rows(self, now: datetime, results: list[CheckResult],
                                known_prefix: str | None = None,
                                removed_reason: str = "device_removed",
                                observe: bool = True) -> None:
        """Same work inside the caller's transaction (network polling skips the agent-gap logic)."""
        if observe:
            self._observe(now)
        seen: set[str] = set()
        for r in results:
            seen.add(r.component)
            metrics = dict(r.metrics) if isinstance(r.metrics, dict) else {}
            # V3.6: labels and internal selection keys live on CheckResult, not in metrics_json.
            label = r.label or metrics.pop("label", None)
            for internal in ("label", "primary", "device_id"):
                metrics.pop(internal, None)
            if not isinstance(label, str) or not label:
                label = r.component
            stored = CheckResult(r.component, r.ok, r.detail, metrics, r.checked_at, label)
            self._ensure_component(r.component, label)
            self._upsert_status(stored)
            self._update_component_outage(stored)
        if known_prefix is not None:
            rows = self.conn.execute(
                "SELECT component FROM current_status WHERE component LIKE ?",
                (known_prefix + '%',),
            ).fetchall()
            at = to_iso(now)
            for row in rows:
                code = row[0]
                if code in seen:
                    continue
                self.conn.execute(
                    "UPDATE component_outages SET ended_at = MAX(started_at, ?), end_reason = ? "
                    "WHERE component = ? AND ended_at IS NULL",
                    (at, removed_reason, code),
                )
                self.conn.execute("DELETE FROM current_status WHERE component = ?", (code,))

    def record_network(self, now: datetime, snapshot: NetworkSnapshot,
                       matches: dict[str, str] | None = None) -> None:
        """VAO-51 : enregistre un sondage réseau ; clean state si les droits manquent."""
        state = {
            "polled_at": to_iso(snapshot.polled_at),
            "available": snapshot.ok,
            "error": snapshot.error,
        }
        with self.conn:
            self._set_kv_unlocked(NETWORK_STATE_KEY, json.dumps(state))
        with self.conn:
            self._record_components_rows(now, [CheckResult(
                "network", snapshot.ok, snapshot.error, {}, snapshot.polled_at, "Recensement réseau",
            )], observe=False)
        if not snapshot.ok:
            return

        self.mark_network_absent(now)
        self.upsert_network_devices(snapshot.devices, now, matches)
        seen = {d.mac for d in snapshot.devices}
        with self.conn:
            if seen:
                self.conn.execute(
                    "UPDATE network_devices SET online = 0 WHERE mac NOT IN (%s)" %
                    ",".join("?" * len(seen)), tuple(seen),
                )
            else:
                self.conn.execute("UPDATE network_devices SET online = 0")

        cutoff = to_iso(now - NETWORK_ABSENT_AFTER)
        recent = [r for r in self.list_network_devices() if r["last_seen_at"] >= cutoff]
        results = []
        for row in recent:
            online = bool(row["online"])
            label = row["hostname"] or row["vendor"] or "Appareil inconnu"
            results.append(CheckResult(
                f"net:{row['mac']}", online, None if online else "absent",
                {"online": int(online)}, now, label,
            ))
        with self.conn:
            self._record_components_rows(
                now, results, known_prefix="net:", removed_reason="device_absent", observe=False,
            )

    def network_state(self) -> dict:
        """Dernier résultat de sondage, sans aucune adresse IP."""
        raw = self.get_kv(NETWORK_STATE_KEY)
        if raw is None:
            return {"polled_at": None, "available": False, "error": "inventaire non encore réalisé"}
        return json.loads(raw)

    def network_device_rows(self) -> list[dict]:
        """Appareils vus depuis le dernier sondage moins 7 jours : les absents ne comptent pas."""
        rows = self.list_network_devices()
        if not rows:
            return []
        polled_at = self.network_state().get("polled_at")
        ref = from_iso(polled_at) if polled_at else max(from_iso(r["last_seen_at"]) for r in rows)
        cutoff = to_iso(ref - NETWORK_ABSENT_AFTER)
        return [r for r in rows if r["last_seen_at"] >= cutoff]

    def _set_kv_unlocked(self, key: str, value: str) -> None:
        self.conn.execute(
            "INSERT INTO kv (key, value) VALUES (?, ?) "
            "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
            (key, value),
        )

    def mark_network_absent(self, now: datetime, absent_after: timedelta = NETWORK_ABSENT_AFTER) -> int:
        """VAO-51: devices silent > 7 days leave the count and have their outage closed as device_absent."""
        limit = to_iso(now - absent_after)
        rows = self.conn.execute(
            "SELECT mac FROM network_devices WHERE last_seen_at < ?", (limit,),
        ).fetchall()
        at = to_iso(now)
        changed = 0
        with self.conn:
            for row in rows:
                mac = row[0]
                self.conn.execute("UPDATE network_devices SET online = 0 WHERE mac = ?", (mac,))
                self.conn.execute(
                    "UPDATE component_outages SET ended_at = MAX(started_at, ?), end_reason = 'device_absent' "
                    "WHERE component = ? AND ended_at IS NULL",
                    (at, f"net:{mac}"),
                )
                changed += 1
        return changed

    def purge_network_devices(self, limit: datetime) -> int:
        """VAO-51: purge network devices not seen since limit, with their component rows/outages."""
        lim = to_iso(limit)
        with self.conn:
            rows = self.conn.execute("SELECT mac FROM network_devices WHERE last_seen_at < ?", (lim,)).fetchall()
            macs = [r[0] for r in rows]
            for mac in macs:
                code = f"net:{mac}"
                self.conn.execute("DELETE FROM component_outages WHERE component = ?", (code,))
                self.conn.execute("DELETE FROM current_status WHERE component = ?", (code,))
                self.conn.execute("DELETE FROM components WHERE code = ?", (code,))
                self.conn.execute("DELETE FROM network_devices WHERE mac = ?", (mac,))
                self._delete_network_extras(mac)
        return len(macs)

    def upsert_network_devices(self, devices, now: datetime,
                               ha_matches: dict[str, str] | None = None,
                               first_seen_at: datetime | None = None) -> dict[str, bool]:
        """VAO-51: upsert LAN devices (no IP stored). Returns {mac: seen_before}.

        `first_seen_at` recule le premier visa (référence silencieuse du Deco) ; par défaut,
        c'est l'instant du premier sondage qui le fixe.
        """
        seen_before: dict[str, bool] = {}
        with self.conn:
            for d in devices:
                row = self.conn.execute("SELECT mac FROM network_devices WHERE mac = ?", (d.mac,)).fetchone()
                seen_before[d.mac] = row is not None
                ha_id = (ha_matches or {}).get(d.mac)
                first_seen = to_iso(first_seen_at or d.seen_at) if row is None else None
                if row is None:
                    self.conn.execute(
                        "INSERT INTO network_devices (mac, hostname, vendor, link, first_seen_at, last_seen_at, online, ha_device_id) "
                        "VALUES (?,?,?,?,?,?,?,?)",
                        (d.mac, d.hostname, d.vendor, d.link, first_seen, to_iso(d.seen_at),
                         int(d.online), ha_id),
                    )
                else:
                    self.conn.execute(
                        "UPDATE network_devices SET hostname=COALESCE(?,hostname), vendor=COALESCE(?,vendor), "
                        "link=?, last_seen_at=?, online=?, "
                        "ha_device_id=COALESCE(?,ha_device_id) WHERE mac=?",
                        (d.hostname, d.vendor, d.link, to_iso(d.seen_at), int(d.online), ha_id, d.mac),
                    )
                # VAO-90 : la dernière IPv4 connue survit à un sondage sans adresse.
                if d.ip:
                    self._set_kv_unlocked(NET_IP_PREFIX + d.mac, d.ip)
        return seen_before

    def list_network_devices(self) -> list[dict]:
        rows = self.conn.execute(
            "SELECT mac, hostname, vendor, link, first_seen_at, last_seen_at, online, ha_device_id FROM network_devices "
            "ORDER BY last_seen_at DESC"
        ).fetchall()
        return [dict(r) for r in rows]

    def network_ips(self) -> dict[str, str]:
        """VAO-90 : {mac: dernière IPv4 connue}, rangée en kv par le sondage."""
        return {r[0][len(NET_IP_PREFIX):]: r[1] for r in self.conn.execute(
            "SELECT key, value FROM kv WHERE key LIKE ?", (NET_IP_PREFIX + "%",))}

    def network_profile(self, mac: str) -> dict:
        """VAO-90 : personnalisation d'un appareil ({} par défaut, JSON illisible toléré)."""
        raw = self.get_kv(NET_PROFILE_PREFIX + mac)
        if not raw:
            return {}
        try:
            data = json.loads(raw)
        except ValueError:
            return {}
        if not isinstance(data, dict):
            return {}
        return {k: data.get(k) for k in PROFILE_FIELDS}

    def network_profiles(self) -> dict[str, dict]:
        """VAO-90 : {mac: personnalisation} pour les profils lisibles."""
        profiles: dict[str, dict] = {}
        for key, value in self.conn.execute(
                "SELECT key, value FROM kv WHERE key LIKE ?", (NET_PROFILE_PREFIX + "%",)):
            try:
                data = json.loads(value)
            except ValueError:
                continue
            if isinstance(data, dict):
                profiles[key[len(NET_PROFILE_PREFIX):]] = {k: data.get(k) for k in PROFILE_FIELDS}
        return profiles

    def set_network_profile(self, mac: str, fields: dict, now: datetime) -> dict | None:
        """VAO-90 : fusionne les clés présentes de `fields` (None efface) ; None si la MAC est inconnue."""
        if self.conn.execute("SELECT 1 FROM network_devices WHERE mac = ?", (mac,)).fetchone() is None:
            return None
        current = self.network_profile(mac)
        merged = {k: current.get(k) for k in PROFILE_FIELDS}
        for key in PROFILE_FIELDS:
            if key in fields:
                value = fields[key]
                merged[key] = (value.strip() or None) if isinstance(value, str) else value
        self.set_kv(NET_PROFILE_PREFIX + mac, json.dumps({**merged, "updated_at": to_iso(now)}))
        return merged

    def _delete_network_extras(self, mac: str) -> None:
        """VAO-90 : IP et personnalisation disparaissent avec l'appareil purgé."""
        self.conn.execute("DELETE FROM kv WHERE key IN (?, ?)",
                          (NET_IP_PREFIX + mac, NET_PROFILE_PREFIX + mac))

    def latest(self) -> dict[str, CheckResult]:
        rows = self.conn.execute(
            "SELECT s.component, s.ok, s.detail, s.metrics_json, s.checked_at, c.label "
            "FROM current_status s JOIN components c ON c.code = s.component ORDER BY s.rowid"
        ).fetchall()
        return {
            comp: CheckResult(
                comp, bool(ok), detail, json.loads(mj), from_iso(at),
                None if comp in STATIC_COMPONENTS else label,
            )
            for comp, ok, detail, mj, at, label in rows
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
            network_count = 0
            rows = self.conn.execute("SELECT mac FROM network_devices WHERE last_seen_at < ?", (lim,)).fetchall()
            for row in rows:
                code = f"net:{row[0]}"
                self.conn.execute("DELETE FROM component_outages WHERE component = ?", (code,))
                self.conn.execute("DELETE FROM current_status WHERE component = ?", (code,))
                self.conn.execute("DELETE FROM components WHERE code = ?", (code,))
                self.conn.execute("DELETE FROM network_devices WHERE mac = ?", (row[0],))
                self._delete_network_extras(row[0])
                network_count += 1
        return PurgeReport(*counts, network_devices=network_count)

    def get_kv(self, key: str) -> str | None:
        row = self.conn.execute("SELECT value FROM kv WHERE key = ?", (key,)).fetchone()
        return row[0] if row else None

    def record_agent_status(self, now: datetime, status: str, error_count: int = 0) -> None:
        """Enregistre l'état de l'agent dans la table agent_status (VAO-55, corrigée en V3.7).

        * `status` : 'ok', 'error' ou 'offline'
        * `error_count` : compteur d'erreurs consécutives
        * `last_success` : epoch du dernier succès (mis à jour seulement si status='ok')
        * `last_seen_at` : epoch de ce cycle (toujours mis à jour)
        """
        ts = int(now.timestamp())
        with self.conn:
            self.conn.execute(
                """UPDATE agent_status
                   SET status = ?, error_count = ?, last_seen_at = ?, updated_at = ?,
                       last_success = CASE WHEN ? = 'ok' THEN ? ELSE last_success END
                   WHERE id = 1""",
                (status, error_count, ts, ts, status, ts),
            )

    def get_agent_status(self) -> dict | None:
        """Ligne unique agent_status (dict status/last_success/last_seen_at/error_count),
        ou None si la table n'existe pas encore (schéma < 5 non migré)."""
        try:
            row = self.conn.execute(
                "SELECT status, last_success, last_seen_at, error_count FROM agent_status WHERE id = 1"
            ).fetchone()
        except sqlite3.OperationalError:
            return None
        if row is None:
            return None
        return {
            "status": row[0], "last_success": row[1],
            "last_seen_at": row[2], "error_count": row[3],
        }

    def set_kv(self, key: str, value: str) -> None:
        with self.conn:
            self.conn.execute(
                "INSERT INTO kv (key, value) VALUES (?, ?) "
                "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                (key, value),
            )

    def set_followed(self, device_id: str, entity_ids: list[str]) -> list[str]:
        """VAO-76 : remplace la sélection de CET appareil (clé kv par appareil), renvoie la liste triée."""
        ids = sorted({e for e in entity_ids if isinstance(e, str) and e})
        self.set_kv(_followed_key(device_id), json.dumps(ids))
        return ids

    def followed(self, device_id: str) -> list[str]:
        """VAO-76 : sélection de CET appareil, triée ([] par défaut)."""
        return _read_followed(self.get_kv(_followed_key(device_id)))

    def followed_devices(self) -> list[str]:
        """VAO-76 : identifiants des appareils ayant une sélection (même vide)."""
        return [r[0][len(FOLLOWED_PREFIX):] for r in self.conn.execute(
            "SELECT key FROM kv WHERE key LIKE ? ORDER BY key", (FOLLOWED_PREFIX + "%",))]

    def followed_union(self) -> set[str]:
        """VAO-76 : toutes les entités suivies par au moins un appareil."""
        union: set[str] = set()
        for row in self.conn.execute("SELECT value FROM kv WHERE key LIKE ?", (FOLLOWED_PREFIX + "%",)):
            union.update(_read_followed(row[0]))
        return union

    def prune_followed(self, known_ids: set[str]) -> int:
        """VAO-76 : une entité disparue de Home Assistant quitte toutes les sélections."""
        removed = 0
        for device_id in self.followed_devices():
            current = self.followed(device_id)
            kept = [e for e in current if e in known_ids]
            if len(kept) != len(current):
                removed += len(current) - len(kept)
                self.set_followed(device_id, kept)
        return removed
