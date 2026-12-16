"""SQLite schema v2 (outages, observation periods, speed samples) and migration from the v1 `checks` table.

The SQL below mirrors the "Schéma SQL" section of doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md
(test_schema_documented.py guards the match). The leading `PRAGMA foreign_keys = ON;` of the model is not part
of it: connect() sets it, and it cannot be changed inside a transaction anyway.
"""
import json
import sqlite3
from contextlib import contextmanager
from dataclasses import dataclass
from datetime import datetime, timedelta

from reseau_agent.timeutil import from_iso, to_iso

SCHEMA_VERSION = 5
GAP = timedelta(minutes=3)  # a longer silence of the agent means it was stopped
OUTAGE_COMPONENTS = ("freebox", "home_assistant", "tapo")
STATIC_COMPONENTS = ("freebox", "home_assistant", "tapo", "agent")

# V3.6 (VAO-50): component_outages.end_reason also accepts 'device_removed' for HA/Meross
# components that disappear from Home Assistant's registry.
# V3.6 (VAO-51): v4 also accepts 'device_absent' for network devices silent > 7 days.
SCHEMA_V2_SQL = """
CREATE TABLE components (
  code  TEXT PRIMARY KEY,
  label TEXT NOT NULL
);
INSERT INTO components (code, label) VALUES
  ('freebox', 'Freebox'), ('home_assistant', 'Home Assistant'),
  ('tapo', 'Appareils Tapo'), ('agent', 'Agent (PC)');

CREATE TABLE current_status (
  component    TEXT PRIMARY KEY REFERENCES components(code),
  ok           INTEGER NOT NULL CHECK (ok IN (0, 1)),
  detail       TEXT,
  metrics_json TEXT NOT NULL DEFAULT '{}',
  checked_at   TEXT NOT NULL
);

CREATE TABLE component_outages (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  component  TEXT NOT NULL REFERENCES components(code),
  started_at TEXT NOT NULL,
  ended_at   TEXT,
  end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped', 'device_removed', 'device_absent')),
  CHECK (ended_at IS NULL OR ended_at >= started_at),
  CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE UNIQUE INDEX ux_component_outages_open ON component_outages(component) WHERE ended_at IS NULL;
CREATE INDEX ix_component_outages_period ON component_outages(component, started_at);
CREATE INDEX ix_component_outages_end ON component_outages(ended_at);

CREATE TABLE entities (
  entity_id     TEXT PRIMARY KEY,
  friendly_name TEXT,
  domain        TEXT NOT NULL,
  first_seen_at TEXT NOT NULL,
  last_seen_at  TEXT NOT NULL
);
CREATE INDEX ix_entities_domain ON entities(domain);
CREATE INDEX ix_entities_last_seen ON entities(last_seen_at);

CREATE TABLE entity_outages (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  entity_id  TEXT NOT NULL REFERENCES entities(entity_id),
  started_at TEXT NOT NULL,
  ended_at   TEXT,
  end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped', 'entity_removed')),
  CHECK (ended_at IS NULL OR ended_at >= started_at),
  CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE UNIQUE INDEX ux_entity_outages_open ON entity_outages(entity_id) WHERE ended_at IS NULL;
CREATE INDEX ix_entity_outages_period ON entity_outages(entity_id, started_at);
CREATE INDEX ix_entity_outages_end ON entity_outages(ended_at);

CREATE TABLE observation_periods (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  started_at   TEXT NOT NULL,
  last_seen_at TEXT NOT NULL,
  CHECK (last_seen_at >= started_at)
);
CREATE INDEX ix_observation_periods_last ON observation_periods(last_seen_at);

CREATE TABLE speed_samples (
  sampled_at     TEXT PRIMARY KEY,
  rate_down_mbps REAL NOT NULL,
  rate_up_mbps   REAL NOT NULL,
  line_down_mbps REAL,
  line_up_mbps   REAL
) WITHOUT ROWID;

CREATE TABLE IF NOT EXISTS kv (key TEXT PRIMARY KEY, value TEXT NOT NULL);

CREATE TABLE network_devices (
  mac           TEXT PRIMARY KEY,
  hostname      TEXT,
  vendor        TEXT,
  link          TEXT NOT NULL,
  first_seen_at TEXT NOT NULL,
  last_seen_at  TEXT NOT NULL,
  online        INTEGER NOT NULL,
  ha_device_id  TEXT
);
CREATE INDEX ix_network_devices_last_seen ON network_devices(last_seen_at);
"""


@dataclass(frozen=True)
class MigrationReport:
    component_outages: int
    speed_samples: int
    observation_periods: int


def connect(path: str) -> sqlite3.Connection:
    conn = sqlite3.connect(path, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys = ON")
    return conn


@contextmanager
def _transaction(conn: sqlite3.Connection):
    """One explicit transaction (DDL included); joins the caller's if one is already open."""
    if conn.in_transaction:
        yield
        return
    conn.execute("BEGIN")
    try:
        yield
    except BaseException:
        if conn.in_transaction:
            conn.execute("ROLLBACK")
        raise
    conn.execute("COMMIT")


def _user_version(conn: sqlite3.Connection) -> int:
    return conn.execute("PRAGMA user_version").fetchone()[0]


def _has_table(conn: sqlite3.Connection, name: str) -> bool:
    return conn.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", (name,)).fetchone() is not None


def _create_v2_schema(conn: sqlite3.Connection) -> None:
    # executescript() would commit implicitly: run the statements one by one inside our transaction.
    statement = ""
    for line in SCHEMA_V2_SQL.splitlines(keepends=True):
        statement += line
        if sqlite3.complete_statement(statement):
            conn.execute(statement)
            statement = ""
    if statement.strip():
        raise ValueError("incomplete SQL statement in SCHEMA_V2_SQL")


def ensure_schema(conn: sqlite3.Connection) -> None:
    """Bring the database to the latest schema version. No-op when already up to date."""
    version = _user_version(conn)
    if version >= SCHEMA_VERSION:
        return
    if version < 2:
        if _has_table(conn, "checks"):
            migrate_v1_to_v2(conn)
        else:
            with _transaction(conn):
                _create_v2_schema(conn)
                conn.execute("PRAGMA user_version = 4")
            # VAO-55 (V3.7) : une base neuve doit aussi recevoir agent_status (v5),
            # sans attendre un redémarrage ; on laisse donc les migrations suivantes tourner.
        version = _user_version(conn)
    if version < 3:
        migrate_v2_to_v3(conn)
        version = _user_version(conn)
    if version < 4:
        migrate_v3_to_v4(conn)
    if version < 5:
        migrate_v4_to_v5(conn)


def migrate_v1_to_v2(conn: sqlite3.Connection) -> MigrationReport:
    """Create the v2 schema if needed, convert `checks` (left untouched) and set user_version = 2, atomically.

    Does nothing (empty report) on a database that is already v2.
    """
    if _user_version(conn) >= 2:
        return MigrationReport(0, 0, 0)
    with _transaction(conn):
        if not _has_table(conn, "components"):
            _create_v2_schema(conn)
        report = _convert_checks(conn)
        conn.execute("PRAGMA user_version = 2")
    return report


def migrate_v2_to_v3(conn: sqlite3.Connection) -> None:
    """Widen component_outages.end_reason to accept 'device_removed' (VAO-50, v3).

    SQLite cannot ALTER a CHECK constraint: rebuild the table atomically, preserving data.
    Idempotent: no-op when already >= v3.
    """
    if _user_version(conn) >= 3:
        return
    with _transaction(conn):
        conn.execute("PRAGMA foreign_keys = OFF")
        conn.execute("""
            CREATE TABLE component_outages_new (
              id         INTEGER PRIMARY KEY AUTOINCREMENT,
              component  TEXT NOT NULL REFERENCES components(code),
              started_at TEXT NOT NULL,
              ended_at   TEXT,
              end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped', 'device_removed')),
              CHECK (ended_at IS NULL OR ended_at >= started_at),
              CHECK ((ended_at IS NULL) = (end_reason IS NULL))
            )
        """)
        conn.execute("""
            INSERT INTO component_outages_new (id, component, started_at, ended_at, end_reason)
            SELECT id, component, started_at, ended_at, end_reason FROM component_outages
        """)
        conn.execute("DROP TABLE component_outages")
        conn.execute("ALTER TABLE component_outages_new RENAME TO component_outages")
        conn.execute("CREATE UNIQUE INDEX ux_component_outages_open ON component_outages(component) WHERE ended_at IS NULL")
        conn.execute("CREATE INDEX ix_component_outages_period ON component_outages(component, started_at)")
        conn.execute("CREATE INDEX ix_component_outages_end ON component_outages(ended_at)")
        conn.execute("PRAGMA foreign_keys = ON")
        fk = conn.execute("PRAGMA foreign_key_check(component_outages)").fetchall()
        if fk:
            raise sqlite3.IntegrityError(f"foreign key check failed: {fk}")
        conn.execute("PRAGMA user_version = 3")


def migrate_v3_to_v4(conn: sqlite3.Connection) -> None:
    """VAO-51 (v4): add network_devices and allow component_outages.end_reason = 'device_absent'.

    SQLite cannot ALTER a CHECK constraint: rebuild component_outages atomically, preserving data.
    Idempotent: no-op when already >= v4.
    """
    if _user_version(conn) >= 4:
        return
    with _transaction(conn):
        conn.execute("PRAGMA foreign_keys = OFF")
        conn.execute("""
            CREATE TABLE component_outages_new (
              id         INTEGER PRIMARY KEY AUTOINCREMENT,
              component  TEXT NOT NULL REFERENCES components(code),
              started_at TEXT NOT NULL,
              ended_at   TEXT,
              end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped', 'device_removed', 'device_absent')),
              CHECK (ended_at IS NULL OR ended_at >= started_at),
              CHECK ((ended_at IS NULL) = (end_reason IS NULL))
            )
        """)
        conn.execute("""
            INSERT INTO component_outages_new (id, component, started_at, ended_at, end_reason)
            SELECT id, component, started_at, ended_at, end_reason FROM component_outages
        """)
        conn.execute("DROP TABLE component_outages")
        conn.execute("ALTER TABLE component_outages_new RENAME TO component_outages")
        conn.execute("CREATE UNIQUE INDEX ux_component_outages_open ON component_outages(component) WHERE ended_at IS NULL")
        conn.execute("CREATE INDEX ix_component_outages_period ON component_outages(component, started_at)")
        conn.execute("CREATE INDEX ix_component_outages_end ON component_outages(ended_at)")
        conn.execute("""
            CREATE TABLE IF NOT EXISTS network_devices (
              mac           TEXT PRIMARY KEY,
              hostname      TEXT,
              vendor        TEXT,
              link          TEXT NOT NULL,
              first_seen_at TEXT NOT NULL,
              last_seen_at  TEXT NOT NULL,
              online        INTEGER NOT NULL,
              ha_device_id  TEXT
            )
        """)
        conn.execute("CREATE INDEX IF NOT EXISTS ix_network_devices_last_seen ON network_devices(last_seen_at)")
        conn.execute("PRAGMA foreign_keys = ON")
        fk = conn.execute("PRAGMA foreign_key_check").fetchall()
        if fk:
            raise sqlite3.IntegrityError(f"foreign key check failed: {fk}")
        conn.execute("PRAGMA user_version = 4")


def migrate_v4_to_v5(conn: sqlite3.Connection) -> None:
    """VAO-55 (v5): add agent_status table for dedicated agent state tracking.

    Tables created:
      - agent_status: single-row table tracking agent online/offline state,
        last success, error count, and last display timestamp.
    Idempotent: no-op when already >= v5.
    """
    if _user_version(conn) >= 5:
        return
    with _transaction(conn):
        conn.execute("""
            CREATE TABLE agent_status (
              id          INTEGER PRIMARY KEY CHECK(id = 1),
              last_success INTEGER NOT NULL DEFAULT 0,
              status        TEXT NOT NULL DEFAULT 'offline',
              last_seen_at  INTEGER NOT NULL DEFAULT 0,
              error_count   INTEGER NOT NULL DEFAULT 0,
              updated_at    INTEGER NOT NULL DEFAULT 0
            )
        """)
        conn.execute("""
            INSERT INTO agent_status (id, last_success, status, last_seen_at, error_count, updated_at)
            VALUES (1, 0, 'offline', 0, 0, 0)
        """)
        conn.execute("PRAGMA user_version = 5")


def _convert_checks(conn: sqlite3.Connection) -> MigrationReport:
    checks = [
        (r[0], bool(r[1]), r[2], r[3], from_iso(r[4]))
        for r in conn.execute(
            "SELECT component, ok, detail, metrics_json, checked_at FROM checks ORDER BY checked_at, id"
        )
    ]
    periods = _observation_periods(checks)
    gaps = [(periods[i][1], periods[i + 1][0]) for i in range(len(periods) - 1)]
    for start, last in periods:
        conn.execute("INSERT INTO observation_periods (started_at, last_seen_at) VALUES (?, ?)",
                     (to_iso(start), to_iso(last)))
    outages = sum(_convert_outages(conn, checks, c, gaps) for c in OUTAGE_COMPONENTS)
    speeds = _convert_speeds(conn, checks)
    _convert_current_status(conn, checks)
    return MigrationReport(outages, speeds, len(periods))


def _observation_periods(checks) -> list[tuple[datetime, datetime]]:
    """[first row, last row before a silence of more than 3 minutes] from the `agent` rows."""
    periods: list[list[datetime]] = []
    for component, _ok, _detail, _metrics, at in checks:
        if component != "agent":
            continue
        if periods and at - periods[-1][1] <= GAP:
            periods[-1][1] = at
        else:
            periods.append([at, at])
    return [(a, b) for a, b in periods]


def _convert_outages(conn, checks, component: str, gaps) -> int:
    """ok->ko opens an outage, ko->ok closes it `recovered`; an outage open at an agent gap is closed
    `agent_stopped` at the last agent row before the gap (or at its own start if it began after that row,
    so ended_at >= started_at holds) and the walk restarts from a clean state. An outage still open at
    the end of the data stays open: the agent's start-up logic closes it if the agent was stopped."""
    rows: list[tuple[str, str, str | None, str | None]] = []
    open_start: datetime | None = None
    pending = list(gaps)

    def close(at: datetime, reason: str) -> None:
        nonlocal open_start
        rows.append((component, to_iso(open_start), to_iso(max(at, open_start)), reason))
        open_start = None

    for comp, ok, _detail, _metrics, at in checks:
        if comp != component:
            continue
        while pending and at >= pending[0][1]:
            gap_start, _ = pending.pop(0)
            if open_start is not None:
                close(gap_start, "agent_stopped")
        if not ok and open_start is None:
            open_start = at
        elif ok and open_start is not None:
            close(at, "recovered")
    if open_start is not None and pending:  # a gap came after the last row of this component
        close(pending[0][0], "agent_stopped")
    if open_start is not None:
        rows.append((component, to_iso(open_start), None, None))
    conn.executemany(
        "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?, ?, ?, ?)", rows)
    return len(rows)


def _rate(metrics: dict, key: str) -> float | None:
    value = metrics.get(key)
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return None
    return float(value)


def _convert_speeds(conn, checks) -> int:
    """Successful freebox rows with both rates; line rates are unknown in v1 (NULL). First row wins per second."""
    count = 0
    for component, ok, _detail, metrics_json, at in checks:
        if component != "freebox" or not ok:
            continue
        metrics = json.loads(metrics_json)
        down, up = _rate(metrics, "down_mbps"), _rate(metrics, "up_mbps")
        if down is None or up is None:
            continue
        count += conn.execute(
            "INSERT OR IGNORE INTO speed_samples (sampled_at, rate_down_mbps, rate_up_mbps) VALUES (?, ?, ?)",
            (to_iso(at), down, up),
        ).rowcount
    return count


def _convert_current_status(conn, checks) -> None:
    """Last check of each known component. A component never seen in `checks` gets no row: the first v2
    cycle writes it."""
    last = {}
    for row in checks:  # already in time order
        last[row[0]] = row
    known = {r[0] for r in conn.execute("SELECT code FROM components")}
    for component, ok, detail, metrics_json, at in last.values():
        if component in known:
            conn.execute(
                "INSERT INTO current_status (component, ok, detail, metrics_json, checked_at) VALUES (?,?,?,?,?)",
                (component, int(ok), detail, metrics_json, to_iso(at)),
            )
