from datetime import datetime, timedelta, timezone

from reseau_agent.models import CheckResult
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def check(component, at, ok=True, detail=None, metrics=None):
    return CheckResult(component=component, ok=ok, detail=detail, metrics=metrics or {}, checked_at=at)


def test_dynamic_component_outage_and_removal(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    store.record_components(T0, [check("meross:switch.a", T0, ok=True, metrics={"label": "Prise"})])
    row = store.conn.execute("SELECT code, label FROM components WHERE code=?", ("meross:switch.a",)).fetchone()
    assert tuple(row) == ("meross:switch.a", "Prise")
    # goes unavailable
    t1 = T0 + timedelta(minutes=1)
    store.record_components(t1, [check("meross:switch.a", t1, ok=False, metrics={"label": "Prise"})])
    o = store.conn.execute("SELECT ended_at, end_reason FROM component_outages WHERE component=?", ("meross:switch.a",)).fetchone()
    assert tuple(o) == (None, None)
    # removed -> closed as device_removed
    t2 = T0 + timedelta(minutes=2)
    store.record_components(t2, [], known_prefix="meross:")
    o = store.conn.execute("SELECT ended_at, end_reason FROM component_outages WHERE component=?", ("meross:switch.a",)).fetchone()
    assert tuple(o) == (to_iso(t2), "device_removed")
    # current status removed
    assert store.conn.execute("SELECT 1 FROM current_status WHERE component=?", ("meross:switch.a",)).fetchone() is None


def test_dynamic_component_recovery(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    store.record_components(T0, [check("meross:switch.a", T0, ok=False, metrics={"label": "Prise"})])
    t1 = T0 + timedelta(minutes=1)
    store.record_components(t1, [check("meross:switch.a", t1, ok=True, metrics={"label": "Prise"})])
    o = store.conn.execute("SELECT ended_at, end_reason FROM component_outages WHERE component=?", ("meross:switch.a",)).fetchone()
    assert tuple(o) == (to_iso(t1), "recovered")
