import pytest
from conftest import seeded_store
from fastapi.testclient import TestClient

from reseau_agent.api import create_app
from reseau_agent.stats import StatsService
from reseau_agent.store import Store
from reseau_agent.timeutil import from_iso

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}
A, B = "2026-12-09T00:00:00Z", "2026-12-11T00:00:00Z"
PATHS = ("/stats/components", "/stats/box", "/stats/entities", "/stats/entities/light.a")


def make_client(store, now=B, keep_days=65):
    async def get_states():
        return []

    stats = StatsService(store, "Europe/Paris", keep_days, lambda: from_iso(now))
    return TestClient(create_app(TOKEN, lambda: {}, get_states, stats, keep_days))


def seeded_client(tmp_path):
    store, now = seeded_store(
        tmp_path, (A, B), entities=[("light.a", "A", A, B), ("light.b", "B", A, B)],
        entity_outages=[("light.b", "2026-12-10T00:00:00Z", "2026-12-10T06:00:00Z")])
    return make_client(store)


def test_stats_routes_require_the_token(tmp_path):
    client = seeded_client(tmp_path)
    for path in PATHS:
        assert client.get(path).status_code == 401
        assert client.get(path, headers={"Authorization": "Bearer nope"}).status_code == 401
        assert client.get(path, headers=AUTH).status_code in (200, 404)
    assert client.get("/stats/box").json() == {"error": "unauthorized"}


def test_days_defaults_to_60(tmp_path):
    assert seeded_client(tmp_path).get("/stats/components", headers=AUTH).json()["days"] == 60


def test_days_above_keep_days_is_clamped(tmp_path):
    r = seeded_client(tmp_path).get("/stats/components?days=500", headers=AUTH)
    assert r.status_code == 200 and r.json()["days"] == 65


@pytest.mark.parametrize("days", ["0", "-3", "abc"])
def test_invalid_days_returns_422(tmp_path, days):
    client = seeded_client(tmp_path)
    for path in PATHS:
        assert client.get(f"{path}?days={days}", headers=AUTH).status_code == 422
    assert client.get("/stats/entities?limit=1001", headers=AUTH).status_code == 422
    assert client.get("/stats/entities?offset=-1", headers=AUTH).status_code == 422


def test_unknown_entity_returns_404_with_error_body(tmp_path):
    r = seeded_client(tmp_path).get("/stats/entities/light.nope", headers=AUTH)
    assert r.status_code == 404
    assert r.json() == {"error": "entity_not_found"}


def test_empty_database_returns_200_with_null_availability_and_empty_lists(tmp_path):
    client = make_client(Store(str(tmp_path / "empty.db")))
    comps = client.get("/stats/components", headers=AUTH)
    assert comps.status_code == 200
    assert all(c["availability_pct"] is None for c in comps.json()["components"])
    box = client.get("/stats/box", headers=AUTH)
    assert box.status_code == 200 and box.json()["availability"]["availability_pct"] is None
    assert box.json()["speeds"]["daily"] == []
    ents = client.get("/stats/entities", headers=AUTH)
    assert ents.status_code == 200
    assert ents.json()["entities"] == [] and ents.json()["total"] == 0


def test_entities_are_sorted_from_least_to_most_available(tmp_path):
    client = seeded_client(tmp_path)
    body = client.get("/stats/entities", headers=AUTH).json()
    assert [e["entity_id"] for e in body["entities"]] == ["light.b", "light.a"]
    assert body["total"] == 2
    page = client.get("/stats/entities?limit=1&offset=1", headers=AUTH).json()
    assert [e["entity_id"] for e in page["entities"]] == ["light.a"]


def test_components_shape_lists_labels(tmp_path):
    body = seeded_client(tmp_path).get("/stats/components", headers=AUTH).json()
    # VAO-56 (V3.7): the agent component is part of the infrastructure rows.
    assert [c["id"] for c in body["components"]] == ["freebox", "home_assistant", "tapo", "agent"]
    assert all(c["label"] for c in body["components"])
    assert set(body["components"][0]) == {
        "id", "label", "availability_pct", "outage_count", "total_downtime_s", "longest_outage_s", "daily"}
