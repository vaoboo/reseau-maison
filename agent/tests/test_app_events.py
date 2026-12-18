from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from reseau_agent.api import create_app
from reseau_agent.app_events import AppEventStore, EntityDownTracker

T0 = datetime(2026, 12, 18, 12, 0, tzinfo=timezone.utc)
TOK = {"Authorization": "Bearer secret-test"}


def make_store(tmp_path):
    return AppEventStore(str(tmp_path / "t.db"))


def test_entity_down_alerts_once_after_threshold_for_opted_only(tmp_path):
    store = make_store(tmp_path)
    store.set_settings(threshold_minutes=15, entity_ids=["sensor.a"])
    tr = EntityDownTracker(store)
    # opted, down 14 min -> rien ; 16 min -> 1 événement ; encore -> pas de doublon
    assert tr.update(T0, {"sensor.a": T0 - timedelta(minutes=14), "sensor.b": T0 - timedelta(minutes=99)}) == []
    ev = tr.update(T0, {"sensor.a": T0 - timedelta(minutes=16), "sensor.b": T0 - timedelta(minutes=99)})
    assert len(ev) == 1 and ev[0]["kind"] == "entity" and ev[0]["entity_id"] == "sensor.a"
    assert tr.update(T0, {"sensor.a": T0 - timedelta(minutes=30)}) == []
    # revenu puis retombe durablement -> nouvelle alerte
    assert tr.update(T0, {}) == []
    ev2 = tr.update(T0, {"sensor.a": T0 - timedelta(minutes=16)})
    assert len(ev2) == 1


def test_entity_without_last_changed_tracked_from_first_seen(tmp_path):
    store = make_store(tmp_path)
    store.set_settings(threshold_minutes=5, entity_ids=["light.x"])
    tr = EntityDownTracker(store)
    assert tr.update(T0, {"light.x": None}) == []
    assert len(tr.update(T0 + timedelta(minutes=6), {"light.x": None})) == 1


def test_events_ack_and_cap(tmp_path):
    store = make_store(tmp_path)
    store.append({"kind": "component", "title": "t", "body": "b", "entity_id": None, "mac": None, "created_at": T0.isoformat()})
    pending = store.pending()
    assert len(pending) == 1
    store.ack([pending[0]["id"]])
    assert store.pending() == []


def test_api_endpoints_auth_and_flow(tmp_path):
    store = make_store(tmp_path)
    app = create_app("secret-test", lambda: {}, None, app_events=store)
    c = TestClient(app)
    assert c.get("/app-events").status_code == 401
    r = c.put("/app-events/settings", json={"threshold_minutes": 5, "entity_ids": ["sensor.a"]}, headers=TOK)
    assert r.status_code == 200 and r.json()["threshold_minutes"] == 5
    store.append({"kind": "network", "title": "Nouveau", "body": "x", "entity_id": None, "mac": "AA:BB:CC:DD:EE:01", "created_at": T0.isoformat()})
    r = c.get("/app-events", headers=TOK)
    assert r.status_code == 200 and len(r.json()["events"]) == 1
    eid = r.json()["events"][0]["id"]
    r = c.post("/app-events/ack", json={"ids": [eid]}, headers=TOK)
    assert r.status_code == 200
    assert c.get("/app-events", headers=TOK).json()["events"] == []
    # seuil invalide refusé
    assert c.put("/app-events/settings", json={"threshold_minutes": 999, "entity_ids": []}, headers=TOK).status_code == 400
