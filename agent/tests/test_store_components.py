import sqlite3
from datetime import datetime, timedelta, timezone

import pytest
from conftest import check
from reseau_agent.models import CheckResult, SpeedSample
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def new_store(tmp_path):
    return Store(str(tmp_path / "t.db"))


def outages(store, table="component_outages"):
    return [tuple(r) for r in store.conn.execute(
        f"SELECT * FROM {table} ORDER BY id")]


def test_record_cycle_upserts_current_status_for_each_component(tmp_path):
    store = new_store(tmp_path)
    r1 = CheckResult("freebox", True, "ok", {"down_mbps": 1.5}, T0)
    store.record_cycle(T0, [r1, check("agent", T0)])
    t1 = T0 + timedelta(minutes=1)
    r2 = CheckResult("freebox", True, None, {"down_mbps": 2.5}, t1)
    store.record_cycle(t1, [r2, check("agent", t1)])
    latest = store.latest()
    assert set(latest) == {"freebox", "agent"}
    assert latest["freebox"] == r2
    assert store.conn.execute("SELECT COUNT(*) FROM current_status").fetchone()[0] == 2


def test_first_failed_check_opens_outage_at_that_time(tmp_path):
    store = new_store(tmp_path)
    t = T0 + timedelta(seconds=20)
    store.record_cycle(T0, [check("tapo", t, ok=False)])
    rows = outages(store)
    assert [(r[1], r[2], r[3], r[4]) for r in rows] == [("tapo", to_iso(t), None, None)]


def test_second_failed_check_does_not_open_second_outage(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("tapo", T0, ok=False)])
    t1 = T0 + timedelta(minutes=1)
    store.record_cycle(t1, [check("tapo", t1, ok=False)])
    assert len(outages(store)) == 1


def test_first_success_closes_outage_recovered(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("freebox", T0, ok=False)])
    t1 = T0 + timedelta(minutes=1)
    store.record_cycle(t1, [check("freebox", t1)])
    t2 = T0 + timedelta(minutes=2)
    store.record_cycle(t2, [check("freebox", t2)])
    rows = outages(store)
    assert [(r[2], r[3], r[4]) for r in rows] == [(to_iso(T0), to_iso(t1), "recovered")]


def test_agent_component_never_gets_an_outage(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("agent", T0, ok=False)])
    assert outages(store) == []


def test_first_start_opens_observation_period(tmp_path):
    store = new_store(tmp_path)
    store.start_observation(T0)
    rows = store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods").fetchall()
    assert [tuple(r) for r in rows] == [(to_iso(T0), to_iso(T0))]


def test_restart_within_3_minutes_continues_period(tmp_path):
    store = new_store(tmp_path)
    store.start_observation(T0)
    store.record_cycle(T0, [check("tapo", T0, ok=False)])
    store.start_observation(T0 + timedelta(minutes=3))  # exactly the gap: not "strictly greater"
    assert store.conn.execute("SELECT COUNT(*) FROM observation_periods").fetchone()[0] == 1
    assert outages(store)[0][3] is None


def test_restart_after_gap_closes_period_and_open_outages_agent_stopped(tmp_path):
    t0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)
    store = Store(str(tmp_path / 't.db'))
    store.start_observation(t0)
    store.record_cycle(t0, [check('home_assistant', t0, ok=False)])
    t1 = t0 + timedelta(minutes=1)
    store.record_cycle(t1, [check('home_assistant', t1, ok=False)])
    store.start_observation(t0 + timedelta(hours=3))
    row = store.conn.execute('SELECT ended_at, end_reason FROM component_outages').fetchone()
    assert (row['ended_at'], row['end_reason']) == (to_iso(t1), 'agent_stopped')
    assert store.conn.execute('SELECT COUNT(*) FROM observation_periods').fetchone()[0] == 2


def test_record_cycle_without_period_opens_one_at_now(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("agent", T0)])
    rows = store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods").fetchall()
    assert [tuple(r) for r in rows] == [(to_iso(T0), to_iso(T0))]


def test_record_cycle_after_sleep_gap_restarts_period_and_closes_outages(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("tapo", T0, ok=False)])
    t1 = T0 + timedelta(minutes=1)
    store.record_cycle(t1, [check("tapo", t1, ok=False)])
    t2 = t1 + timedelta(hours=2)  # PC slept
    store.record_cycle(t2, [check("tapo", t2, ok=False)])
    rows = outages(store)
    assert [(r[2], r[3], r[4]) for r in rows] == [
        (to_iso(T0), to_iso(t1), "agent_stopped"), (to_iso(t2), None, None)]
    periods = [tuple(r) for r in store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods")]
    assert periods == [(to_iso(T0), to_iso(t1)), (to_iso(t2), to_iso(t2))]


def test_gap_closing_never_ends_an_outage_before_its_start(tmp_path):
    store = new_store(tmp_path)
    store.start_observation(T0)
    # outage whose check time is later than the cycle's `now` (and thus than last_seen_at)
    late = T0 + timedelta(seconds=30)
    store.record_cycle(T0, [check("freebox", late, ok=False)])
    store.start_observation(T0 + timedelta(hours=1))
    row = outages(store)[0]
    assert (row[2], row[3], row[4]) == (to_iso(late), to_iso(late), "agent_stopped")


def test_recovery_never_ends_an_outage_before_its_start(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0 + timedelta(seconds=30), [check("freebox", T0 + timedelta(seconds=30), ok=False)])
    store.record_cycle(T0 + timedelta(seconds=31), [check("freebox", T0, ok=True)])  # clock went back
    row = outages(store)[0]
    assert row[3] == row[2] and row[4] == "recovered"


def test_record_cycle_updates_last_seen_each_cycle(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("agent", T0)])
    t1 = T0 + timedelta(minutes=2)
    store.record_cycle(t1, [check("agent", t1)])
    row = store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods").fetchone()
    assert (row[0], row[1]) == (to_iso(T0), to_iso(t1))


def test_speed_sample_is_stored(tmp_path):
    store = new_store(tmp_path)
    s = SpeedSample(T0, 12.5, 3.25, 500.0, None)
    store.record_cycle(T0, [check("freebox", T0)], speed=s)
    row = store.conn.execute("SELECT * FROM speed_samples").fetchone()
    assert tuple(row) == (to_iso(T0), 12.5, 3.25, 500.0, None)


def test_duplicate_speed_second_keeps_first(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("freebox", T0)], speed=SpeedSample(T0, 1.0, 1.0, None, None))
    store.record_cycle(T0, [check("freebox", T0)], speed=SpeedSample(T0, 9.0, 9.0, None, None))
    assert [r[0] for r in store.conn.execute("SELECT rate_down_mbps FROM speed_samples")] == [1.0]


def test_no_speed_sample_when_box_is_down(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("freebox", T0, ok=False)])
    assert store.conn.execute("SELECT COUNT(*) FROM speed_samples").fetchone()[0] == 0


def test_cycle_is_atomic(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("freebox", T0)])
    t1 = T0 + timedelta(minutes=1)
    with pytest.raises(sqlite3.IntegrityError):
        store.record_cycle(t1, [check("freebox", t1, ok=False), check("inconnu", t1)])
    assert store.latest()["freebox"].ok is True
    assert store.latest()["freebox"].checked_at == T0
    assert outages(store) == []
    assert store.conn.execute("SELECT last_seen_at FROM observation_periods").fetchone()[0] == to_iso(T0)


def test_entities_not_implemented_until_task_3(tmp_path):
    store = new_store(tmp_path)
    with pytest.raises(NotImplementedError):
        store.record_cycle(T0, [], entities=[])


def test_forward_clock_jump_then_correction_invents_no_outage_duration(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("tapo", T0, ok=True)])
    jump = T0 + timedelta(days=1)
    store.record_cycle(jump, [check("tapo", jump, ok=True)])  # clock +1 day for one cycle
    t2 = T0 + timedelta(minutes=2)  # corrected
    store.record_cycle(t2, [check("tapo", t2, ok=False)])
    t3 = T0 + timedelta(minutes=3)
    store.record_cycle(t3, [check("tapo", t3, ok=False)])
    store.start_observation(T0 + timedelta(days=1, hours=1))  # restart long after
    row = outages(store)[0]
    assert (row[2], row[3], row[4]) == (to_iso(t2), to_iso(t3), "agent_stopped")
    periods = [tuple(r) for r in store.conn.execute("SELECT started_at, last_seen_at FROM observation_periods")]
    assert periods[1] == (to_iso(jump), to_iso(jump))  # the jumped period has zero length
    assert all(started <= last for started, last in periods)


def test_clock_back_below_period_start_opens_new_period_without_error(tmp_path):
    store = new_store(tmp_path)
    store.record_cycle(T0, [check("tapo", T0, ok=False)])
    back = T0 - timedelta(hours=1)
    store.record_cycle(back, [check("agent", back)])
    row = outages(store)[0]
    assert (row[2], row[3], row[4]) == (to_iso(T0), to_iso(T0), "agent_stopped")
    assert store.conn.execute("SELECT COUNT(*) FROM observation_periods").fetchone()[0] == 2


def test_upgrade_from_v1_open_outage_closed_agent_stopped_at_last_agent_row(tmp_path):
    path = str(tmp_path / "v1.db")
    raw = sqlite3.connect(path)
    raw.execute("CREATE TABLE checks (id INTEGER PRIMARY KEY AUTOINCREMENT, component TEXT NOT NULL, "
                "ok INTEGER NOT NULL, detail TEXT, metrics_json TEXT NOT NULL, checked_at TEXT NOT NULL)")
    for minute in (0, 1):
        at = (T0 + timedelta(minutes=minute)).strftime("%Y-%m-%dT%H:%M:%S.%f+00:00")
        raw.execute("INSERT INTO checks (component, ok, detail, metrics_json, checked_at) VALUES "
                    "('agent', 1, NULL, '{}', ?), ('tapo', 0, NULL, '{}', ?)", (at, at))
    raw.commit()
    raw.close()
    store = Store(path)
    assert outages(store)[0][3] is None
    store.start_observation(T0 + timedelta(hours=5))
    row = outages(store)[0]
    assert (row[3], row[4]) == (to_iso(T0 + timedelta(minutes=1)), "agent_stopped")
