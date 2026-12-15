import sqlite3

from reseau_agent.schema import SCHEMA_VERSION, connect, ensure_schema
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso
from datetime import datetime, timezone

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def test_schema_v3_migrates_and_allows_device_removed(tmp_path):
    conn = connect(str(tmp_path / "v3.db"))
    ensure_schema(conn)
    # VAO-55 (V3.7) : ensure_schema amène toujours à la version courante (5).
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    # device_removed is accepted
    conn.execute(
        "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
        ("freebox", to_iso(T0), to_iso(T0), "device_removed"),
    )
    row = conn.execute("SELECT end_reason FROM component_outages").fetchone()
    assert row[0] == "device_removed"


def test_migrate_v2_to_v3_preserves_data(tmp_path):
    # create a v2 db manually
    from reseau_agent.schema import SCHEMA_V2_SQL, _transaction
    conn = connect(str(tmp_path / "v2.db"))
    with _transaction(conn):
        stmt = ""
        for line in SCHEMA_V2_SQL.splitlines(keepends=True):
            stmt += line
            if sqlite3.complete_statement(stmt):
                conn.execute(stmt)
                stmt = ""
        conn.execute("PRAGMA user_version = 2")
        conn.execute(
            "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
            ("tapo", to_iso(T0), to_iso(T0), "recovered"),
        )
    ensure_schema(conn)
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    rows = conn.execute("SELECT component, end_reason FROM component_outages").fetchall()
    assert [tuple(r) for r in rows] == [("tapo", "recovered")]
    # can now insert device_removed
    conn.execute(
        "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
        ("freebox", to_iso(T0), to_iso(T0), "device_removed"),
    )
