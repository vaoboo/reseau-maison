"""VAO-76 : endpoints GET/PUT /followed, sélection par appareil (en-tête X-Device-Id)."""
from fastapi.testclient import TestClient

from reseau_agent.api import create_app

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}


def make_client(followed_get=None, followed_set=None):
    async def get_states():
        return []

    app = create_app(
        TOKEN, lambda: {}, get_states,
        followed_get=followed_get, followed_set=followed_set,
    )
    return TestClient(app)


def _store():
    data: dict[str, list[str]] = {}

    def get(device_id: str) -> list[str]:
        return data.get(device_id, [])

    def put(device_id: str, ids: list[str]) -> list[str]:
        data[device_id] = sorted(ids)
        return data[device_id]

    return data, get, put


def test_followed_round_trip_per_device():
    data, get, put = _store()
    client = make_client(get, put)
    h1 = {**AUTH, "X-Device-Id": "dev-1"}
    h2 = {**AUTH, "X-Device-Id": "dev-2"}
    assert client.get("/followed", headers=h1).json() == {"device_id": "dev-1", "entity_ids": []}
    r = client.put("/followed", headers=h1, json={"entity_ids": ["light.a"]})
    assert r.status_code == 200
    assert r.json() == {"device_id": "dev-1", "entity_ids": ["light.a"]}
    assert client.get("/followed", headers=h2).json()["entity_ids"] == []
    assert data == {"dev-1": ["light.a"]}


def test_followed_put_accepts_an_empty_selection():
    data, get, put = _store()
    data["dev-1"] = ["light.a"]
    client = make_client(get, put)
    r = client.put("/followed", headers={**AUTH, "X-Device-Id": "dev-1"}, json={"entity_ids": []})
    assert r.status_code == 200
    assert r.json()["entity_ids"] == []


def test_followed_requires_a_device_id():
    client = make_client(lambda d: [], lambda d, ids: [])
    assert client.get("/followed", headers=AUTH).status_code == 400
    assert client.put("/followed", headers=AUTH, json={"entity_ids": []}).status_code == 400
    assert client.get("/followed", headers={**AUTH, "X-Device-Id": "  "}).json() == {
        "error": "device_id_required"}


def test_followed_rejects_an_invalid_device_id():
    client = make_client(lambda d: [], lambda d, ids: [])
    for bad in ("a:b", "a b", "x" * 65, "../../etc"):
        r = client.get("/followed", headers={**AUTH, "X-Device-Id": bad})
        assert r.status_code == 400, bad
        assert r.json() == {"error": "invalid_device_id"}, bad


def test_followed_put_rejects_a_bad_body():
    client = make_client(lambda d: [], lambda d, ids: [])
    h = {**AUTH, "X-Device-Id": "dev-1"}
    assert client.put("/followed", headers=h, json={"entity_ids": "nope"}).status_code == 422
    assert client.put("/followed", headers=h, json={}).json()["entity_ids"] == []


def test_followed_requires_the_token():
    client = make_client(lambda d: [], lambda d, ids: [])
    assert client.get("/followed", headers={"X-Device-Id": "dev-1"}).status_code == 401
    assert client.put("/followed", headers={"X-Device-Id": "dev-1"}, json={"entity_ids": []}).status_code == 401
