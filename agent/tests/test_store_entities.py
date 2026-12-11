from datetime import datetime, timedelta, timezone

from conftest import check
from reseau_agent.models import EntityState
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def new_store(tmp_path):
    return Store(str(tmp_path / "t.db"))


def ent(entity_id="light.a", state="on", name=None):
    return EntityState(entity_id, name, entity_id.split(".")[0], state)


def at(minutes):
    return T0 + timedelta(minutes=minutes)


def cycle(store, minutes, entities):
    store.record_cycle(at(minutes), [check("agent", at(minutes))], entities=entities)


def outages(store):
    return [tuple(r) for r in store.conn.execute(
        "SELECT entity_id, started_at, ended_at, end_reason FROM entity_outages ORDER BY id")]


def test_entity_becoming_unavailable_opens_outage_and_recovery_closes_it(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent()])
    cycle(s, 1, [ent(state="unavailable")])
    assert outages(s) == [("light.a", to_iso(at(1)), None, None)]
    cycle(s, 2, [ent(state="unavailable")])
    assert len(outages(s)) == 1
    cycle(s, 3, [ent(state="on")])
    assert outages(s) == [("light.a", to_iso(at(1)), to_iso(at(3)), "recovered")]


def test_unknown_state_is_not_an_outage(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unknown")])
    assert outages(s) == []
    cycle(s, 1, [ent(state="unavailable")])
    cycle(s, 2, [ent(state="unknown")])
    assert outages(s) == [("light.a", to_iso(at(1)), to_iso(at(2)), "recovered")]


def test_entity_first_seen_unavailable_opens_outage_at_first_seen(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    assert outages(s) == [("light.a", to_iso(at(0)), None, None)]


def test_removed_entity_closes_open_outage_entity_removed(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable"), ent("light.b")])
    cycle(s, 1, [ent("light.b")])
    assert outages(s) == [("light.a", to_iso(at(0)), to_iso(at(1)), "entity_removed")]


def test_empty_list_closes_every_open_outage(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    cycle(s, 1, [])
    assert outages(s)[0][3] == "entity_removed"


def test_entity_returning_after_removal_is_tracked_again_without_duplicate_row(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    cycle(s, 1, [])
    cycle(s, 2, [ent(state="unavailable", name="Back")])
    assert s.conn.execute("SELECT COUNT(*) FROM entities").fetchone()[0] == 1
    assert s.conn.execute("SELECT first_seen_at, friendly_name FROM entities").fetchone()[:] == (to_iso(at(0)), "Back")
    assert [o[3] for o in outages(s)] == ["entity_removed", None]
    assert outages(s)[1][1] == to_iso(at(2))


def test_entities_none_leaves_entity_tables_untouched(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    before = (outages(s), [tuple(r) for r in s.conn.execute("SELECT * FROM entities")])
    cycle(s, 1, None)
    after = (outages(s), [tuple(r) for r in s.conn.execute("SELECT * FROM entities")])
    assert before == after


def test_friendly_name_is_updated(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(name="Old")])
    cycle(s, 1, [ent(name="New")])
    assert s.conn.execute("SELECT friendly_name, domain FROM entities").fetchone()[:] == ("New", "light")


def test_last_seen_at_is_updated_every_cycle(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(), ent("light.b")])
    cycle(s, 1, [ent()])
    rows = dict(s.conn.execute("SELECT entity_id, last_seen_at FROM entities").fetchall())
    assert rows == {"light.a": to_iso(at(1)), "light.b": to_iso(at(0))}
    assert s.conn.execute("SELECT first_seen_at FROM entities WHERE entity_id='light.a'").fetchone()[0] == to_iso(at(0))


def test_agent_stopped_closes_entity_outage_on_restart_gap(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    cycle(s, 30, [ent(state="unavailable")])
    o = outages(s)
    assert o[0][3] == "agent_stopped" and o[1] == ("light.a", to_iso(at(30)), None, None)


# V3.2-21 (G9): an entity already unavailable when the agent (re)starts. Home Assistant's last_changed says
# since when; the outage starts there, or continues the outage closed by the stop, not at the restart time.

def ent_since(minutes, entity_id="light.a", state="unavailable"):
    return EntityState(entity_id, None, entity_id.split(".")[0], state, to_iso(at(minutes)))


def test_entity_seen_unavailable_starts_at_its_last_changed(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent_since(-56)])
    assert outages(s) == [("light.a", to_iso(at(-56)), None, None)]


def test_restart_continues_the_outage_closed_by_the_stop(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent_since(-5)])
    cycle(s, 1, [ent_since(-5)])
    cycle(s, 60, [ent_since(-5)])  # silence over RESTART_GAP: agent stopped, then restarted
    assert outages(s) == [("light.a", to_iso(at(-5)), None, None)]


def test_restart_after_a_new_drop_during_the_stop_starts_at_last_changed(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent_since(-5, state="on")])
    cycle(s, 60, [ent_since(30)])  # went unavailable at 30, while the agent was stopped
    assert outages(s) == [("light.a", to_iso(at(30)), None, None)]


def test_restart_does_not_continue_an_outage_that_changed_state_meanwhile(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent_since(-5)])
    cycle(s, 60, [ent_since(30)])  # recovered then down again while stopped: a new outage from 30
    assert outages(s) == [("light.a", to_iso(at(-5)), to_iso(at(0)), "agent_stopped"),
                          ("light.a", to_iso(at(30)), None, None)]


def test_last_changed_never_starts_an_outage_before_the_previous_one_ended_nor_after_now(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [ent(state="unavailable")])
    cycle(s, 2, [ent()])
    cycle(s, 3, [ent_since(1)])  # inconsistent last_changed: clamped to the previous end
    assert outages(s)[1] == ("light.a", to_iso(at(2)), None, None)
    s2 = Store(str(tmp_path / "t2.db"))
    cycle(s2, 0, [ent_since(10)])  # in the future: now
    assert outages(s2) == [("light.a", to_iso(at(0)), None, None)]


def test_unreadable_last_changed_falls_back_to_now(tmp_path):
    s = new_store(tmp_path)
    cycle(s, 0, [EntityState("light.a", None, "light", "unavailable", "hier")])
    assert outages(s) == [("light.a", to_iso(at(0)), None, None)]
