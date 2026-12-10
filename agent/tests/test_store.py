from datetime import datetime, timedelta, timezone

from conftest import check
from reseau_agent.models import CheckResult
from reseau_agent.store import Store

NOW = datetime(2026, 12, 10, tzinfo=timezone.utc)


def test_record_cycle_and_latest_returns_most_recent_per_component(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    t1 = NOW - timedelta(hours=1)
    store.record_cycle(t1, [check("freebox", t1), check("tapo", t1)])
    newest = CheckResult("freebox", False, "down", {"rx": 1.5, "n": 2}, NOW)
    store.record_cycle(NOW, [newest])
    latest = store.latest()
    assert latest["freebox"] == newest
    assert latest["tapo"].checked_at == t1
    assert set(latest) == {"freebox", "tapo"}


def test_purge_older_than_is_a_noop_until_task_6(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    store.record_cycle(NOW, [check("freebox", NOW)])
    assert store.purge_older_than(NOW + timedelta(days=1)) == 0
    assert store.latest()["freebox"].checked_at == NOW


def test_purge_on_empty_database_returns_zero(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    assert store.purge_older_than(NOW) == 0


def test_kv_roundtrip(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    assert store.get_kv("k") is None
    store.set_kv("k", "v1")
    store.set_kv("k", "v2")
    assert store.get_kv("k") == "v2"
