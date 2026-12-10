import json
import sqlite3
from datetime import datetime, timezone

from reseau_agent.models import CheckResult

_SCHEMA = """
CREATE TABLE IF NOT EXISTS checks (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    component TEXT NOT NULL,
    ok INTEGER NOT NULL,
    detail TEXT,
    metrics_json TEXT NOT NULL,
    checked_at TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_checks_checked_at ON checks(checked_at);
CREATE INDEX IF NOT EXISTS idx_checks_component_checked_at ON checks(component, checked_at);
CREATE TABLE IF NOT EXISTS kv (key TEXT PRIMARY KEY, value TEXT NOT NULL);
"""


def _to_text(dt: datetime) -> str:
    """Fixed-width UTC ISO 8601, so lexical order equals chronological order."""
    if dt.tzinfo is None:
        raise ValueError("datetime must be timezone-aware")
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f+00:00")


def _from_text(text: str) -> datetime:
    return datetime.fromisoformat(text)


class Store:
    def __init__(self, path: str) -> None:
        self._db = sqlite3.connect(path, check_same_thread=False)
        self._db.executescript(_SCHEMA)
        self._db.commit()

    def record(self, results: list[CheckResult]) -> None:
        with self._db:
            self._db.executemany(
                "INSERT INTO checks (component, ok, detail, metrics_json, checked_at) VALUES (?, ?, ?, ?, ?)",
                [
                    (r.component, int(r.ok), r.detail, json.dumps(r.metrics), _to_text(r.checked_at))
                    for r in results
                ],
            )

    def latest(self) -> dict[str, CheckResult]:
        rows = self._db.execute(
            "SELECT c.component, c.ok, c.detail, c.metrics_json, c.checked_at FROM checks c "
            "JOIN (SELECT component, MAX(checked_at) AS m FROM checks GROUP BY component) l "
            "ON c.component = l.component AND c.checked_at = l.m "
            "ORDER BY c.id"
        ).fetchall()
        return {
            comp: CheckResult(comp, bool(ok), detail, json.loads(mj), _from_text(at))
            for comp, ok, detail, mj, at in rows
        }

    def purge_older_than(self, cutoff: datetime) -> int:
        with self._db:
            cur = self._db.execute("DELETE FROM checks WHERE checked_at < ?", (_to_text(cutoff),))
        return cur.rowcount

    def get_kv(self, key: str) -> str | None:
        row = self._db.execute("SELECT value FROM kv WHERE key = ?", (key,)).fetchone()
        return row[0] if row else None

    def set_kv(self, key: str, value: str) -> None:
        with self._db:
            self._db.execute(
                "INSERT INTO kv (key, value) VALUES (?, ?) "
                "ON CONFLICT(key) DO UPDATE SET value = excluded.value",
                (key, value),
            )
