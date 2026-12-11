from datetime import datetime, timezone

from fastapi.testclient import TestClient

from reseau_agent.api import create_app, normalize_entity
from reseau_agent.collectors.home_assistant import HaUnreachable
from reseau_agent.models import CheckResult

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}
NOW = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def make_client(latest=None, states=None, exc=None):
    async def get_states():
        if exc:
            raise exc
        return states if states is not None else []

    app = create_app(TOKEN, lambda: latest or {}, get_states)
    return TestClient(app)


def test_status_and_entities_require_token():
    client = make_client()
    for path in ("/status", "/entities"):
        assert client.get(path).status_code == 401
        assert client.get(path, headers={"Authorization": "Bearer nope"}).status_code == 401
        assert client.get(path, headers={"Authorization": TOKEN}).status_code == 401
        assert client.get(path, headers={"Authorization": f"Basic {TOKEN}"}).status_code == 401
        assert client.get(path, headers=AUTH).status_code == 200
    assert client.get("/status").json() == {"error": "unauthorized"}


def test_docs_routes_are_disabled():
    client = make_client()
    for path in ("/docs", "/redoc", "/openapi.json"):
        assert client.get(path).status_code == 404


def test_status_shape_lists_components_with_labels():
    latest = {
        "agent": CheckResult("agent", True, None, {"cpu": 12.5}, NOW),
        "freebox": CheckResult("freebox", False, "injoignable", {}, NOW),
        "tapo": CheckResult("tapo", True, "3/3", {"online": 3, "total": 3}, NOW),
    }
    body = make_client(latest).get("/status", headers=AUTH).json()
    assert body["generated_at"].endswith("+00:00")
    assert [c["id"] for c in body["components"]] == ["freebox", "tapo", "agent"]
    assert body["components"][0] == {
        "id": "freebox",
        "label": "Freebox",
        "ok": False,
        "detail": "injoignable",
        "metrics": {},
        "checked_at": NOW.isoformat(),
    }
    assert body["components"][1]["label"] == "Wifi Tapo"
    assert body["components"][1]["metrics"] == {"online": 3, "total": 3}
    assert body["components"][2]["label"] == "Agent (PC)"


def test_status_returns_tapo_offline_list_apart_from_metrics():
    latest = {
        "freebox": CheckResult("freebox", True, None, {"down_mbps": 4.0}, NOW),
        "tapo": CheckResult("tapo", False, "1/2", {"online": 1, "total": 2, "offline_ids": ["switch.b"]}, NOW),
    }
    comps = make_client(latest).get("/status", headers=AUTH).json()["components"]
    tapo = next(c for c in comps if c["id"] == "tapo")
    assert tapo["metrics"] == {"online": 1, "total": 2}
    assert tapo["offline"] == ["switch.b"]
    freebox = next(c for c in comps if c["id"] == "freebox")
    assert "offline" not in freebox


def test_status_tapo_without_offline_ids_gives_an_empty_list():
    # Home Assistant down: the agent does not know which devices are offline.
    latest = {"tapo": CheckResult("tapo", False, "inconnu", {"online": 0, "total": 2}, NOW)}
    tapo = make_client(latest).get("/status", headers=AUTH).json()["components"][0]
    assert tapo["offline"] == [] and tapo["metrics"] == {"online": 0, "total": 2}


def test_entities_handles_missing_unit_name_and_nested_attributes():
    states = [
        {
            "entity_id": "sensor.temp",
            "state": "21.5",
            "attributes": {"friendly_name": "Temp", "unit_of_measurement": "°C", "x": [1, {"a": None}]},
            "last_changed": "2026-12-10T08:00:00+00:00",
        },
        {"entity_id": "light.lamp", "state": "on", "attributes": None, "last_changed": None},
        {"state": "on"},
        {"entity_id": 5},
        {"entity_id": "nodot", "state": None, "attributes": {"friendly_name": 3, "unit_of_measurement": 4}},
    ]
    ents = make_client(states=states).get("/entities", headers=AUTH).json()["entities"]
    assert [e["entity_id"] for e in ents] == ["sensor.temp", "light.lamp", "nodot"]
    assert ents[0]["domain"] == "sensor"
    assert ents[0]["friendly_name"] == "Temp"
    assert ents[0]["unit"] == "°C"
    assert ents[0]["attributes"]["x"] == [1, {"a": None}]
    assert ents[1] == {
        "entity_id": "light.lamp", "domain": "light", "state": "on",
        "friendly_name": None, "unit": None, "last_changed": "", "attributes": {},
    }
    assert ents[2]["domain"] == "nodot"
    assert ents[2]["state"] == "unknown"
    assert ents[2]["friendly_name"] is None and ents[2]["unit"] is None


def test_normalize_entity_non_dict_attributes():
    assert normalize_entity({"entity_id": "a.b", "attributes": "x"})["attributes"] == {}


def test_entities_empty_list_returns_empty_array():
    body = make_client(states=[]).get("/entities", headers=AUTH).json()
    assert body["entities"] == []
    assert "generated_at" in body


def test_entities_returns_503_with_error_body_when_ha_unreachable():
    r = make_client(exc=HaUnreachable("down")).get("/entities", headers=AUTH)
    assert r.status_code == 503
    assert r.json() == {"error": "home_assistant_unreachable"}
