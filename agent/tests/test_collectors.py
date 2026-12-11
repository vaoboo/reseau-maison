import hashlib
import hmac
import json
from datetime import datetime, timezone

import httpx
import pytest

from reseau_agent.collectors.freebox import FreeboxCollector
from reseau_agent.collectors.home_assistant import HaUnreachable, HomeAssistantClient
from reseau_agent.collectors.tapo import _OFFLINE_STATES, tapo_check

NOW = datetime(2026, 12, 10, 12, 0, tzinfo=timezone.utc)


def _client(handler) -> httpx.AsyncClient:
    return httpx.AsyncClient(transport=httpx.MockTransport(handler))


def test_tapo_offline_states_follow_rule_e4():
    # unknown is not an outage (same rule as the entities, E4)
    assert _OFFLINE_STATES == {"unavailable"}


def test_tapo_check_counts_unavailable_as_offline_and_unknown_as_online():
    states = [
        {"entity_id": "switch.a", "state": "on"},
        {"entity_id": "switch.b", "state": "unavailable"},
        {"entity_id": "switch.c", "state": "unknown"},
        {"entity_id": "switch.d", "state": "off"},
    ]
    r = tapo_check(states, ["switch.a", "switch.b", "switch.c", "switch.d"], NOW)
    assert r.component == "tapo"
    assert r.metrics == {"online": 3, "total": 4, "offline_ids": ["switch.b"]}
    assert r.ok is False
    assert r.detail == "3/4 en ligne"
    assert r.checked_at == NOW


def test_tapo_check_missing_entity_counts_offline_and_is_listed():
    states = [{"entity_id": "switch.a", "state": "on"}]
    r = tapo_check(states, ["switch.zz", "switch.a", "switch.b"], NOW)
    assert r.metrics == {"online": 1, "total": 3, "offline_ids": ["switch.b", "switch.zz"]}
    assert r.ok is False


def test_tapo_check_all_online_ok():
    states = [{"entity_id": "switch.a", "state": "on"}]
    r = tapo_check(states, ["switch.a"], NOW)
    assert r.ok is True


async def test_ha_check_ok_stores_last_states():
    states = [{"entity_id": "a", "state": "on"}, {"entity_id": "b", "state": "off"}]

    def handler(request: httpx.Request) -> httpx.Response:
        assert request.url.path == "/api/states"
        assert request.headers["Authorization"] == "Bearer tok"
        return httpx.Response(200, json=states)

    async with _client(handler) as http:
        ha = HomeAssistantClient("http://ha:8123", "tok", http)
        assert ha.last_states is None
        r = await ha.check(NOW)
    assert r.component == "home_assistant"
    assert r.ok is True
    assert r.detail is None
    assert r.metrics == {"entities": 2}
    assert ha.last_states == states


async def test_ha_check_not_ok_on_connection_error():
    def handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("boom")

    async with _client(handler) as http:
        ha = HomeAssistantClient("http://ha:8123", "tok", http)
        r = await ha.check(NOW)
    assert (r.component, r.ok, r.detail, r.metrics) == ("home_assistant", False, "injoignable", {})
    assert ha.last_states is None


async def test_ha_check_not_ok_on_401_and_resets_last_states():
    calls = {"n": 0}

    def handler(request: httpx.Request) -> httpx.Response:
        calls["n"] += 1
        if calls["n"] == 1:
            return httpx.Response(200, json=[{"entity_id": "a", "state": "on"}])
        return httpx.Response(401)

    async with _client(handler) as http:
        ha = HomeAssistantClient("http://ha:8123", "tok", http)
        assert (await ha.check(NOW)).ok is True
        r = await ha.check(NOW)
    assert r.ok is False
    assert r.detail == "jeton refusé (401)"
    assert ha.last_states is None


async def test_ha_check_detail_403():
    async with _client(lambda request: httpx.Response(403)) as http:
        r = await HomeAssistantClient("http://ha:8123", "tok", http).check(NOW)
    assert (r.ok, r.detail) == (False, "jeton refusé (403)")


async def test_ha_check_500_is_still_injoignable():
    async with _client(lambda request: httpx.Response(500)) as http:
        r = await HomeAssistantClient("http://ha:8123", "tok", http).check(NOW)
    assert (r.ok, r.detail) == (False, "injoignable")


async def test_ha_fetch_states_raises_when_json_is_not_a_list():
    async with _client(lambda request: httpx.Response(200, json={"message": "x"})) as http:
        ha = HomeAssistantClient("http://ha:8123", "tok", http)
        with pytest.raises(HaUnreachable):
            await ha.fetch_states()
        r = await ha.check(NOW)
    assert (r.ok, r.detail) == (False, "injoignable")
    assert ha.last_states is None


def test_tapo_check_ignores_non_dict_items():
    states = ["junk", None, 3, {"entity_id": "switch.a", "state": "on"}]
    r = tapo_check(states, ["switch.a"], NOW)
    assert r.ok is True and r.metrics == {"online": 1, "total": 1, "offline_ids": []}


async def test_ha_fetch_states_raises_on_timeout():
    def handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("slow")

    async with _client(handler) as http:
        ha = HomeAssistantClient("http://ha:8123", "tok", http)
        try:
            await ha.fetch_states()
        except HaUnreachable:
            return
    raise AssertionError("HaUnreachable attendu")


class FakeFreebox:
    def __init__(self, fail_first_connection: bool = False):
        self.fail_first_connection = fail_first_connection
        self.logins = 0
        self.connection_calls = 0
        self.valid_token = None

    def __call__(self, request: httpx.Request) -> httpx.Response:
        path = request.url.path
        if path == "/api_version":
            return httpx.Response(200, json={"api_base_url": "/api/", "api_version": "8.0"})
        if path == "/api/v8/login/" and request.method == "GET":
            return httpx.Response(200, json={"success": True, "result": {"challenge": "chal"}})
        if path == "/api/v8/login/session/":
            data = json.loads(request.content)
            expected = hmac.new(b"apptok", b"chal", hashlib.sha1).hexdigest()
            assert data == {"app_id": "app", "password": expected}
            self.logins += 1
            self.valid_token = f"sess{self.logins}"
            return httpx.Response(
                200, json={"success": True, "result": {"session_token": self.valid_token}}
            )
        if path == "/api/v8/connection/":
            self.connection_calls += 1
            if (
                self.fail_first_connection and self.connection_calls == 1
            ) or request.headers.get("X-Fbx-App-Auth") != self.valid_token:
                return httpx.Response(
                    403, json={"success": False, "error_code": "auth_required"}
                )
            return httpx.Response(
                200,
                json={"success": True, "result": {"rate_down": 125000, "rate_up": 12500}},
            )
        return httpx.Response(404)


async def test_freebox_check_ok_converts_bytes_to_mbps_and_keeps_session():
    fake = FakeFreebox()
    async with _client(fake) as http:
        fb = FreeboxCollector("mafreebox.freebox.fr", "app", "apptok", http)
        r1 = await fb.check(NOW)
        r2 = await fb.check(NOW)
    assert r1.component == "freebox"
    assert r1.ok is True
    assert r1.metrics == {"down_mbps": 1.0, "up_mbps": 0.1}
    assert r2.ok is True
    assert fake.logins == 1


async def test_freebox_relogs_in_after_auth_required():
    fake = FakeFreebox(fail_first_connection=True)
    async with _client(fake) as http:
        fb = FreeboxCollector("mafreebox.freebox.fr", "app", "apptok", http)
        r = await fb.check(NOW)
    assert r.ok is True
    assert r.metrics["down_mbps"] == 1.0
    assert fake.logins == 2


async def test_freebox_unreachable():
    def handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("boom")

    async with _client(handler) as http:
        fb = FreeboxCollector("mafreebox.freebox.fr", "app", "apptok", http)
        r = await fb.check(NOW)
    assert (r.component, r.ok, r.detail, r.metrics) == ("freebox", False, "injoignable", {})
