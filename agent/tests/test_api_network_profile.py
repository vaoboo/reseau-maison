"""VAO-90 : /network enrichi (mac, ip, personnalisation) et PUT /network/devices/{mac}."""
from datetime import datetime, timezone

from fastapi.testclient import TestClient

from reseau_agent.api import create_app
from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.network import list_devices_for_api
from reseau_agent.store import Store

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}
NOW = datetime(2026, 12, 17, 10, 0, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"


def make_client(get_network=None, set_network_profile=None):
    async def get_states():
        return []

    app = create_app(
        TOKEN, lambda: {}, get_states,
        get_network=get_network, set_network_profile=set_network_profile,
    )
    return TestClient(app)


def _memory_store(with_profile=True):
    store = Store(":memory:")
    store.record_network(NOW, NetworkSnapshot(
        [NetworkDevice(M1, "Cam", None, "wifi", True, NOW, "192.0.2.42")], NOW, True, None))
    if with_profile:
        store.set_network_profile(M1, {"custom_name": "Caméra Jardin", "icon": "camera",
                                       "room": "jardin", "custom_link": "wired"}, NOW)
    return store


def _wired(store):
    return (lambda: list_devices_for_api(store, None, NOW),
            lambda mac, fields: store.set_network_profile(mac, fields, NOW))


def test_network_payload_exposes_mac_ip_and_profile():
    get_network, _ = _wired(_memory_store())
    d = make_client(get_network=get_network).get("/network", headers=AUTH).json()["devices"][0]
    assert (d["mac"], d["ip"], d["custom_name"], d["icon"], d["room"], d["custom_link"]) == (
        M1, "192.0.2.42", "Caméra Jardin", "camera", "jardin", "wired")


def test_put_profile_round_trip():
    get_network, put = _wired(_memory_store(with_profile=False))
    r = make_client(get_network=get_network, set_network_profile=put).put(
        f"/network/devices/{M1}", headers=AUTH,
        json={"custom_name": " Caméra Jardin ", "icon": "camera", "room": "jardin", "custom_link": "other"})
    assert r.status_code == 200
    assert r.json() == {"mac": M1, "custom_name": "Caméra Jardin", "icon": "camera",
                        "room": "jardin", "custom_link": "other"}


def test_put_empty_name_means_automatic():
    store = _memory_store()
    get_network, put = _wired(store)
    r = make_client(get_network=get_network, set_network_profile=put).put(
        f"/network/devices/{M1}", headers=AUTH, json={"custom_name": "  "})
    assert r.status_code == 200
    assert r.json()["custom_name"] is None
    assert store.network_profile(M1)["custom_name"] is None


def test_put_rejects_an_invalid_mac():
    client = make_client(set_network_profile=lambda mac, fields: {"mac": mac})
    r = client.put("/network/devices/pas-une-mac", headers=AUTH, json={"room": "salon"})
    assert r.status_code == 400
    assert r.json() == {"error": "invalid_mac"}


def test_put_rejects_an_invalid_profile():
    client = make_client(set_network_profile=lambda mac, fields: {"mac": mac})
    for body in ({"custom_name": "x" * 41}, {"icon": "Bad Icon"}, {"room": "Salle"}, {"custom_link": "ethernet"}):
        r = client.put(f"/network/devices/{M1}", headers=AUTH, json=body)
        assert r.status_code == 400, body
        assert r.json() == {"error": "invalid_profile"}, body


def test_put_unknown_device_is_404():
    client = make_client(set_network_profile=lambda mac, fields: None)
    r = client.put(f"/network/devices/{M1}", headers=AUTH, json={"room": "salon"})
    assert r.status_code == 404
    assert r.json() == {"error": "device_not_found"}


def test_put_requires_the_token():
    client = make_client(set_network_profile=lambda mac, fields: {"mac": mac})
    assert client.put(f"/network/devices/{M1}", json={"room": "salon"}).status_code == 401


def test_put_without_callback_is_503():
    client = make_client()
    r = client.put(f"/network/devices/{M1}", headers=AUTH, json={"room": "salon"})
    assert r.status_code == 503
    assert r.json() == {"error": "unavailable"}
