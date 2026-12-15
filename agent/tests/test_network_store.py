import sqlite3
from datetime import datetime, timedelta, timezone

from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.schema import SCHEMA_VERSION, SCHEMA_V2_SQL, _transaction, connect, ensure_schema
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

T0 = datetime(2026, 12, 14, 22, 40, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"
M2 = "00:53:00:00:00:02"


def _device(mac=M1, name="Sonos Cuisine", online=True, seen_at=T0):
    return NetworkDevice(mac, name, "Documentation", "wifi", online, seen_at)


def _snapshot(devices, now=T0, ok=True, error=None):
    return NetworkSnapshot(devices, now, ok, error)


def test_ensure_schema_reaches_v4_with_network_devices(tmp_path):
    conn = connect(str(tmp_path / "new.db"))
    ensure_schema(conn)
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    cols = {r[1] for r in conn.execute("PRAGMA table_info(network_devices)")}
    assert cols == {"mac", "hostname", "vendor", "link", "first_seen_at", "last_seen_at",
                    "online", "ha_device_id"}
    assert conn.execute(
        "SELECT 1 FROM sqlite_master WHERE type='index' AND name='ix_network_devices_last_seen'"
    ).fetchone() is not None


def test_migrate_v3_to_v4_preserves_data(tmp_path):
    conn = connect(str(tmp_path / "v3.db"))
    with _transaction(conn):
        stmt = ""
        for line in SCHEMA_V2_SQL.splitlines(keepends=True):
            stmt += line
            if sqlite3.complete_statement(stmt):
                conn.execute(stmt)
                stmt = ""
        conn.execute("PRAGMA user_version = 3")
        conn.execute(
            "INSERT INTO component_outages (component, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
            ("freebox", to_iso(T0), to_iso(T0), "device_removed"),
        )
    ensure_schema(conn)
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    assert conn.execute("SELECT end_reason FROM component_outages").fetchone()[0] == "device_removed"


def test_first_sight_creates_device_and_component(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device()]), {M1: "dev1"})
    row = store.conn.execute("SELECT * FROM network_devices").fetchone()
    assert tuple(row) == (M1, "Sonos Cuisine", "Documentation", "wifi", to_iso(T0),
                          to_iso(T0), 1, "dev1")
    latest = store.latest()
    assert latest["network"].ok is True
    assert latest["network"].label == "Recensement réseau"
    assert latest["network"].detail is None
    assert latest[f"net:{M1}"].ok is True
    assert latest[f"net:{M1}"].label == "Sonos Cuisine"
    assert latest[f"net:{M1}"].metrics == {"online": 1}
    assert store.network_state() == {
        "polled_at": to_iso(T0), "available": True, "error": None,
    }


def test_disappearance_opens_outage_then_recovery_closes_it(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device()]))
    t1 = T0 + timedelta(minutes=5)
    store.record_network(t1, _snapshot([], now=t1))
    online = store.conn.execute("SELECT online FROM network_devices WHERE mac = ?", (M1,)).fetchone()[0]
    assert online == 0
    code = f"net:{M1}"
    assert store.latest()[code].ok is False
    row = store.conn.execute(
        "SELECT started_at, ended_at FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(t1), None)

    t2 = t1 + timedelta(minutes=5)
    store.record_network(t2, _snapshot([_device(seen_at=t2)], now=t2))
    row = store.conn.execute(
        "SELECT ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(t2), "recovered")
    assert store.latest()[code].ok is True


def test_device_absent_more_than_seven_days_is_excluded_and_closed(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device()], now=T0))
    missing_at = T0 + timedelta(minutes=5)
    store.record_network(missing_at, _snapshot([], now=missing_at))
    t1 = T0 + timedelta(days=8)
    store.record_network(t1, _snapshot([], now=t1))

    code = f"net:{M1}"
    assert code not in store.latest()
    row = store.conn.execute(
        "SELECT started_at, ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(missing_at), to_iso(t1), "device_absent")
    # La fiche reste pour conserver le premier visa, mais elle ne compte plus.
    assert store.conn.execute("SELECT COUNT(*) FROM network_devices").fetchone()[0] == 1
    assert [r["mac"] for r in store.network_device_rows()] == []

    t2 = t1 + timedelta(minutes=5)
    store.record_network(t2, _snapshot([_device(seen_at=t2)], now=t2))
    row = store.conn.execute("SELECT first_seen_at FROM network_devices WHERE mac = ?", (M1,)).fetchone()
    assert row[0] == to_iso(T0)
    assert store.latest()[code].ok is True


def test_network_device_rows_only_return_recent_devices(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device(M1, "Sonos"), _device(M2, "Tablette")]))
    later = T0 + timedelta(days=8)
    store.record_network(later, _snapshot([_device(M2, "Tablette", seen_at=later)], now=later))
    assert [r["mac"] for r in store.network_device_rows()] == [M2]


def test_rights_error_keeps_last_known_devices_and_reports_global_error(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device()]))
    t1 = T0 + timedelta(minutes=5)
    store.record_network(t1, _snapshot([], now=t1, ok=False, error="droits Réseau/DHCP insuffisants"))
    assert store.latest()["network"].ok is False
    assert store.latest()["network"].detail == "droits Réseau/DHCP insuffisants"
    assert store.latest()[f"net:{M1}"].ok is True
    assert store.conn.execute("SELECT online FROM network_devices").fetchone()[0] == 1
    assert store.network_state()["available"] is False
    assert [r["mac"] for r in store.network_device_rows()] == [M1]


def test_label_falls_back_to_vendor_then_unknown(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([
        NetworkDevice(M1, None, "Sonos, Inc.", "wired", True, T0),
        NetworkDevice(M2, None, None, "wifi", True, T0),
    ]))
    assert store.latest()[f"net:{M1}"].label == "Sonos, Inc."
    assert store.latest()[f"net:{M2}"].label == "Appareil inconnu"


def test_purge_removes_old_network_devices_and_their_components(tmp_path):
    store = Store(str(tmp_path / "s.db"))
    store.record_network(T0, _snapshot([_device(M1), _device(M2, "Tablette")]))
    later = T0 + timedelta(days=70)
    report = store.purge(later)
    assert report.network_devices == 2
    assert store.conn.execute("SELECT COUNT(*) FROM network_devices").fetchone()[0] == 0
    assert store.conn.execute("SELECT COUNT(*) FROM current_status WHERE component LIKE 'net:%'").fetchone()[0] == 0
    assert store.conn.execute("PRAGMA foreign_key_check").fetchall() == []
