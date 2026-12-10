from datetime import datetime, timedelta, timezone

from conftest import check
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

NOW = datetime(2026, 12, 10, 3, 0, tzinfo=timezone.utc)
LIMIT = NOW - timedelta(days=65)


def iso(days):
    """A timestamp `days` days relative to the limit (negative = older)."""
    return to_iso(LIMIT + timedelta(days=days))


def new_store(tmp_path):
    return Store(str(tmp_path / "t.db"))


def count(store, table):
    return store.conn.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]


def add_entity(store, entity_id, last_seen):
    store.conn.execute(
        "INSERT INTO entities (entity_id, friendly_name, domain, first_seen_at, last_seen_at) VALUES (?,?,?,?,?)",
        (entity_id, None, entity_id.split(".")[0], iso(-90), last_seen))


def add_outage(store, table, key, started, ended):
    col = "entity_id" if table == "entity_outages" else "component"
    reason = None if ended is None else "recovered"
    store.conn.execute(f"INSERT INTO {table} ({col}, started_at, ended_at, end_reason) VALUES (?,?,?,?)",
                       (key, started, ended, reason))


def test_purge_deletes_old_closed_outages_samples_and_periods(tmp_path):
    s = new_store(tmp_path)
    add_entity(s, "light.a", iso(-1))
    add_outage(s, "entity_outages", "light.a", iso(-3), iso(-2))
    add_outage(s, "component_outages", "freebox", iso(-3), iso(-2))
    add_outage(s, "component_outages", "freebox", iso(1), iso(2))
    for d in (-2, 2):
        s.conn.execute("INSERT INTO speed_samples (sampled_at, rate_down_mbps, rate_up_mbps) VALUES (?,1,1)",
                       (iso(d),))
    for a, b in ((-5, -4), (-3, -2), (1, 2)):
        s.conn.execute("INSERT INTO observation_periods (started_at, last_seen_at) VALUES (?,?)", (iso(a), iso(b)))
    report = s.purge(LIMIT)
    assert (report.entity_outages, report.component_outages, report.speed_samples,
            report.observation_periods, report.entities) == (1, 1, 1, 2, 1)
    assert count(s, "component_outages") == 1 and count(s, "speed_samples") == 1
    assert count(s, "observation_periods") == 1 and count(s, "entities") == 0


def test_open_outages_are_never_purged(tmp_path):
    s = new_store(tmp_path)
    add_entity(s, "light.a", iso(-1))
    add_outage(s, "entity_outages", "light.a", iso(-30), None)
    add_outage(s, "component_outages", "tapo", iso(-30), None)
    report = s.purge(LIMIT)
    assert (report.entity_outages, report.component_outages, report.entities) == (0, 0, 0)
    assert count(s, "entity_outages") == 1 and count(s, "component_outages") == 1


def test_outage_straddling_the_limit_is_kept_whole(tmp_path):
    s = new_store(tmp_path)
    add_outage(s, "component_outages", "freebox", iso(-1), iso(1))
    assert s.purge(LIMIT).component_outages == 0
    assert tuple(s.conn.execute("SELECT started_at, ended_at FROM component_outages").fetchone()) == (iso(-1), iso(1))


def test_entity_with_remaining_outage_is_kept(tmp_path):
    s = new_store(tmp_path)
    add_entity(s, "light.a", iso(-10))
    add_outage(s, "entity_outages", "light.a", iso(-1), iso(1))
    assert s.purge(LIMIT).entities == 0
    assert count(s, "entities") == 1


def test_unseen_entity_without_outage_is_deleted(tmp_path):
    s = new_store(tmp_path)
    add_entity(s, "light.old", iso(-1))
    add_entity(s, "light.recent", iso(1))
    assert s.purge(LIMIT).entities == 1
    assert [r[0] for r in s.conn.execute("SELECT entity_id FROM entities")] == ["light.recent"]


def test_components_current_status_and_kv_are_untouched(tmp_path):
    s = new_store(tmp_path)
    s.record_cycle(LIMIT - timedelta(days=10), [check("freebox", LIMIT - timedelta(days=10))])
    s.set_kv("alert_state", "x")
    before = [count(s, t) for t in ("components", "current_status", "kv", "observation_periods")]
    s.purge(NOW)
    assert [count(s, t) for t in ("components", "current_status", "kv")] == before[:3]
    assert count(s, "observation_periods") == 1  # the latest period is never deleted


def test_purge_on_empty_database_returns_zeros(tmp_path):
    report = new_store(tmp_path).purge(LIMIT)
    assert (report.entity_outages, report.component_outages, report.speed_samples,
            report.observation_periods, report.entities) == (0, 0, 0, 0, 0)


def test_purge_order_never_violates_foreign_keys(tmp_path):
    s = new_store(tmp_path)
    for i in range(3):
        add_entity(s, f"light.{i}", iso(-5))
        add_outage(s, "entity_outages", f"light.{i}", iso(-9), iso(-8))
    report = s.purge(LIMIT)  # entities can go only because their outages went first
    assert (report.entity_outages, report.entities) == (3, 3)
    assert s.conn.execute("PRAGMA foreign_key_check").fetchall() == []
