from datetime import datetime, timedelta, timezone

from conftest import check
from reseau_agent.models import CheckResult
from reseau_agent.store import Store

NOW = datetime(2026, 12, 10, tzinfo=timezone.utc)


def test_record_and_latest_returns_most_recent_per_component(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    newest = CheckResult("freebox", False, "down", {"rx": 1.5, "n": 2}, NOW)
    store.record([check("freebox", NOW - timedelta(hours=2)), newest, check("tapo", NOW - timedelta(hours=1))])
    latest = store.latest()
    assert latest["freebox"] == newest
    assert latest["tapo"].checked_at == NOW - timedelta(hours=1)
    assert set(latest) == {"freebox", "tapo"}


def test_purge_deletes_only_rows_older_than_cutoff(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    now = datetime(2026, 12, 10, tzinfo=timezone.utc)
    store.record([check("freebox", now - timedelta(days=61)), check("freebox", now - timedelta(days=1))])
    assert store.purge_older_than(now - timedelta(days=60)) == 1
    assert store.latest()["freebox"].checked_at == now - timedelta(days=1)


def test_purge_on_empty_database_returns_zero(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    assert store.purge_older_than(NOW) == 0


def test_kv_roundtrip(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    assert store.get_kv("k") is None
    store.set_kv("k", "v1")
    store.set_kv("k", "v2")
    assert store.get_kv("k") == "v2"


def test_component_checked_at_index_created_on_existing_db(tmp_path):
    import sqlite3
    path = str(tmp_path / "old.db")
    raw = sqlite3.connect(path)
    raw.execute("CREATE TABLE checks (id INTEGER PRIMARY KEY AUTOINCREMENT, component TEXT NOT NULL, "
                "ok INTEGER NOT NULL, detail TEXT, metrics_json TEXT NOT NULL, checked_at TEXT NOT NULL)")
    raw.commit()
    raw.close()
    Store(path)
    names = {r[0] for r in sqlite3.connect(path).execute(
        "SELECT name FROM sqlite_master WHERE type='index'")}
    assert {"idx_checks_checked_at", "idx_checks_component_checked_at"} <= names
