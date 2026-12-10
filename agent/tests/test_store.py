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
