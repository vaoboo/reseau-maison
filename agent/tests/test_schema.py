import json
import sqlite3
from datetime import datetime, timedelta, timezone

import pytest

from reseau_agent.schema import SCHEMA_VERSION, connect, ensure_schema, migrate_v1_to_v2
from reseau_agent.timeutil import from_iso, to_iso

V1_SCHEMA = """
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

T0 = datetime(2026, 12, 1, 10, 0, 0, 123456, tzinfo=timezone.utc)


def v1_text(minutes: float) -> str:
    return (T0 + timedelta(minutes=minutes)).strftime("%Y-%m-%dT%H:%M:%S.%f+00:00")


def z(minutes: float) -> str:
    return to_iso(T0 + timedelta(minutes=minutes))


def make_v1_db(tmp_path):
    conn = connect(str(tmp_path / "v1.db"))
    conn.executescript(V1_SCHEMA)
    return conn


def add(conn, component, ok, minutes, metrics=None, detail=None):
    conn.execute(
        "INSERT INTO checks (component, ok, detail, metrics_json, checked_at) VALUES (?,?,?,?,?)",
        (component, int(ok), detail, json.dumps(metrics if metrics is not None else {}), v1_text(minutes)),
    )
    conn.commit()


def rows(conn, sql):
    return [tuple(r) for r in conn.execute(sql).fetchall()]


def test_ensure_schema_creates_all_tables_and_sets_current_user_version(tmp_path):
    conn = connect(str(tmp_path / "a.db"))
    ensure_schema(conn)
    names = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    assert {"components", "current_status", "component_outages", "entities", "entity_outages",
            "observation_periods", "speed_samples", "kv", "network_devices"} <= names
    assert "checks" not in names
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    assert conn.execute("PRAGMA foreign_keys").fetchone()[0] == 1
    assert [r[0] for r in conn.execute("SELECT code FROM components ORDER BY code")] == [
        "agent", "freebox", "home_assistant", "tapo"]


def test_foreign_keys_are_enforced(tmp_path):
    conn = connect(str(tmp_path / "a.db"))
    ensure_schema(conn)
    with pytest.raises(sqlite3.IntegrityError):
        conn.execute("INSERT INTO component_outages (component, started_at) VALUES ('nope', ?)", (z(0),))


def test_second_open_outage_for_same_component_is_rejected(tmp_path):
    conn = connect(str(tmp_path / "a.db"))
    ensure_schema(conn)
    conn.execute("INSERT INTO component_outages (component, started_at) VALUES ('tapo', ?)", (z(0),))
    with pytest.raises(sqlite3.IntegrityError):
        conn.execute("INSERT INTO component_outages (component, started_at) VALUES ('tapo', ?)", (z(1),))


def test_closed_outage_needs_end_reason_and_ordered_dates(tmp_path):
    conn = connect(str(tmp_path / "a.db"))
    ensure_schema(conn)
    with pytest.raises(sqlite3.IntegrityError):  # end without reason
        conn.execute("INSERT INTO component_outages (component, started_at, ended_at) VALUES ('tapo', ?, ?)",
                     (z(0), z(1)))
    with pytest.raises(sqlite3.IntegrityError):  # end before start
        conn.execute("INSERT INTO component_outages (component, started_at, ended_at, end_reason) "
                     "VALUES ('tapo', ?, ?, 'recovered')", (z(5), z(1)))
    with pytest.raises(sqlite3.IntegrityError):  # reason without end
        conn.execute("INSERT INTO component_outages (component, started_at, end_reason) "
                     "VALUES ('tapo', ?, 'recovered')", (z(5),))


def test_migration_converts_v1_checks(tmp_path):
    conn = make_v1_db(tmp_path)
    for m in range(10):
        add(conn, "agent", True, m)
        ok = not (3 <= m < 6)
        add(conn, "freebox", ok, m, {"down_mbps": 1.0 + m, "up_mbps": 0.5} if ok else {})
    report = migrate_v1_to_v2(conn)
    assert (report.component_outages, report.speed_samples, report.observation_periods) == (1, 7, 1)
    assert rows(conn, "SELECT component, started_at, ended_at, end_reason FROM component_outages") == [
        ("freebox", z(3), z(6), "recovered")]
    assert conn.execute("SELECT COUNT(*) FROM speed_samples").fetchone()[0] == 7
    assert rows(conn, "SELECT started_at, last_seen_at FROM observation_periods") == [(z(0), z(9))]
    assert rows(conn, "SELECT rate_down_mbps, rate_up_mbps, line_down_mbps, line_up_mbps "
                      "FROM speed_samples WHERE sampled_at = '%s'" % z(0)) == [(1.0, 0.5, None, None)]
    assert conn.execute("PRAGMA user_version").fetchone()[0] == 2  # direct v1→v2 migration stays v2
    # current_status: last check of each component, date in v2 format
    assert rows(conn, "SELECT component, ok, checked_at FROM current_status ORDER BY component") == [
        ("agent", 1, z(9)), ("freebox", 1, z(9))]


def test_migration_is_idempotent(tmp_path):
    conn = make_v1_db(tmp_path)
    for m in range(5):
        add(conn, "agent", True, m)
        add(conn, "tapo", m != 2, m, {"online": 1, "total": 2})
    ensure_schema(conn)
    snapshot = [rows(conn, f"SELECT * FROM {t}") for t in
                ("component_outages", "observation_periods", "speed_samples", "current_status")]
    ensure_schema(conn)
    again = [rows(conn, f"SELECT * FROM {t}") for t in
             ("component_outages", "observation_periods", "speed_samples", "current_status")]
    assert snapshot == again
    assert len(snapshot[0]) == 1


def test_migration_on_empty_v1_database(tmp_path):
    conn = make_v1_db(tmp_path)
    ensure_schema(conn)
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    for t in ("component_outages", "observation_periods", "speed_samples", "current_status"):
        assert conn.execute(f"SELECT COUNT(*) FROM {t}").fetchone()[0] == 0
    assert conn.execute("SELECT COUNT(*) FROM components").fetchone()[0] == 4


def test_migration_with_missing_component_and_gaps(tmp_path):
    conn = make_v1_db(tmp_path)
    # agent runs 0..4, stops, runs 20..22 ; tapo never reported
    for m in (0, 1, 2, 3, 4, 20, 21, 22):
        add(conn, "agent", True, m)
    # home_assistant: ko from 3, still ko at the gap, recovers at 21 (after the gap: no open outage)
    for m, ok in ((0, True), (1, True), (2, True), (3, False), (4, False), (20, False), (21, True), (22, True)):
        add(conn, "home_assistant", ok, m)
    # freebox: ok until 4, ko at 21 and 22 (opened after the restart, left open)
    for m, ok in ((0, True), (4, True), (21, False), (22, False)):
        add(conn, "freebox", ok, m, {"down_mbps": 2.0, "up_mbps": 1.0} if ok else {})
    report = migrate_v1_to_v2(conn)
    assert report.observation_periods == 2
    assert rows(conn, "SELECT started_at, last_seen_at FROM observation_periods ORDER BY started_at") == [
        (z(0), z(4)), (z(20), z(22))]
    assert rows(conn, "SELECT component, started_at, ended_at, end_reason FROM component_outages "
                      "ORDER BY component, started_at") == [
        ("freebox", z(21), None, None),
        ("home_assistant", z(3), z(4), "agent_stopped"),
        ("home_assistant", z(20), z(21), "recovered"),
    ]
    assert [r[0] for r in conn.execute("SELECT component FROM current_status ORDER BY component")] == [
        "agent", "freebox", "home_assistant"]  # tapo never seen: no row


def test_outage_started_after_last_agent_row_before_gap_is_not_negative(tmp_path):
    conn = make_v1_db(tmp_path)
    for m in (0, 1, 2, 20):
        add(conn, "agent", True, m)
    add(conn, "tapo", True, 1)
    add(conn, "tapo", False, 2.5)  # between agent row 2 and the gap end
    migrate_v1_to_v2(conn)
    assert rows(conn, "SELECT started_at, ended_at, end_reason FROM component_outages") == [
        (z(2.5), z(2.5), "agent_stopped")]


def test_speed_samples_skip_incomplete_and_keep_first_duplicate_second(tmp_path):
    conn = make_v1_db(tmp_path)
    add(conn, "freebox", True, 0, {"down_mbps": 1.0, "up_mbps": 2.0})
    add(conn, "freebox", True, 0.001, {"down_mbps": 9.0, "up_mbps": 9.0})  # same second
    add(conn, "freebox", True, 1, {"down_mbps": 3.0})  # up missing
    add(conn, "freebox", True, 2, {})
    report = migrate_v1_to_v2(conn)
    assert report.speed_samples == 1
    assert rows(conn, "SELECT sampled_at, rate_down_mbps FROM speed_samples") == [(z(0), 1.0)]


def test_checks_table_is_left_untouched(tmp_path):
    conn = make_v1_db(tmp_path)
    for m in range(4):
        add(conn, "agent", True, m)
        add(conn, "freebox", m != 1, m, {"down_mbps": 1.0, "up_mbps": 1.0})
    before = rows(conn, "SELECT * FROM checks ORDER BY id")
    schema_before = conn.execute("SELECT sql FROM sqlite_master WHERE name='checks'").fetchone()[0]
    ensure_schema(conn)
    assert rows(conn, "SELECT * FROM checks ORDER BY id") == before
    assert conn.execute("SELECT sql FROM sqlite_master WHERE name='checks'").fetchone()[0] == schema_before


def test_failed_migration_rolls_back_everything(tmp_path):
    conn = make_v1_db(tmp_path)
    add(conn, "agent", True, 0)
    conn.execute("INSERT INTO checks (component, ok, detail, metrics_json, checked_at) "
                 "VALUES ('freebox', 1, NULL, 'not json', 'garbage')")
    conn.commit()
    with pytest.raises(Exception):
        ensure_schema(conn)
    assert conn.execute("PRAGMA user_version").fetchone()[0] == 0
    names = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    assert "components" not in names and "checks" in names
    assert conn.execute("SELECT COUNT(*) FROM checks").fetchone()[0] == 2
    assert not conn.in_transaction


def test_timeutil_roundtrip_and_v1_format():
    dt = datetime(2026, 12, 10, 15, 2, 11, 987654, tzinfo=timezone(timedelta(hours=1)))
    assert to_iso(dt) == "2026-12-10T14:02:11Z"
    assert from_iso("2026-12-10T14:02:11Z") == datetime(2026, 12, 10, 14, 2, 11, tzinfo=timezone.utc)
    v1 = from_iso("2026-12-10T14:02:11.987654+00:00")
    assert v1.utcoffset() == timedelta(0) and v1.microsecond == 987654
    with pytest.raises(ValueError):
        to_iso(datetime(2026, 1, 1))
