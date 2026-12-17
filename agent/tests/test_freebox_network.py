import json
from datetime import datetime, timezone

import httpx
import pytest

from reseau_agent.collectors.freebox import FreeboxCollector
from reseau_agent.models import NetworkDevice, NetworkSnapshot

NOW = datetime(2026, 12, 14, 22, 40, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"
M2 = "00:53:00:00:00:02"
M3 = "00:53:00:00:00:03"


class FakeBox:
    def __init__(self, lan=None, leases=None, lan_status=200, lan_error=None):
        self.lan = lan if lan is not None else []
        self.leases = leases if leases is not None else []
        self.lan_status = lan_status
        self.lan_error = lan_error
        self.calls = []
        self.logins = 0

    def __call__(self, request: httpx.Request) -> httpx.Response:
        path = request.url.path
        self.calls.append(path)
        if path == "/api_version":
            return httpx.Response(200, json={"api_base_url": "/api/", "api_version": "8.0"})
        if path == "/api/v8/login/" and request.method == "GET":
            return httpx.Response(200, json={"success": True, "result": {"challenge": "c"}})
        if path == "/api/v8/login/session/":
            self.logins += 1
            return httpx.Response(
                200, json={"success": True, "result": {"session_token": f"s{self.logins}"}}
            )
        if path == "/api/v8/lan/browser/pub/":
            if self.lan_status != 200:
                return httpx.Response(self.lan_status, json=self.lan_error or {})
            return httpx.Response(200, json={"success": True, "result": self.lan})
        if path == "/api/v8/dhcp/dynamic_lease/":
            return httpx.Response(200, json={"success": True, "result": self.leases})
        return httpx.Response(404)


def _client(fake):
    return httpx.AsyncClient(transport=httpx.MockTransport(fake))


def _lan(mac, hostname, link="wifi", active=True):
    return {"mac": mac, "hostname": hostname, "link": link, "active": active}


def _lease(mac, hostname):
    return {"mac": mac, "hostname": hostname}


async def test_fetch_network_merges_lan_and_dhcp_without_any_address():
    fake = FakeBox(
        lan=[_lan(M1, "Sonos Cuisine"), _lan(M2, "PC", "ethernet", False)],
        leases=[_lease(M1, "sonos-cuisine"), _lease(M3, "Tablette")],
    )
    async with _client(fake) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.ok is True and snapshot.error is None and snapshot.polled_at == NOW
    assert snapshot.devices == [
        NetworkDevice(M1, "Sonos Cuisine", "Documentation", "wifi", True, NOW),
        NetworkDevice(M2, "PC", "Documentation", "wired", False, NOW),
        NetworkDevice(M3, "Tablette", "Documentation", "wired", True, NOW),
    ]
    assert "/api/v8/lan/browser/pub/" in fake.calls
    assert "/api/v8/dhcp/dynamic_lease/" in fake.calls


async def test_fetch_network_keeps_dhcp_name_when_lan_has_no_hostname():
    fake = FakeBox(lan=[_lan(M1, None)], leases=[_lease(M1, "Imprimante")])
    async with _client(fake) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices[0].hostname == "Imprimante"
    assert snapshot.devices[0].link == "wifi"


async def test_fetch_network_uses_box_vendor_when_available():
    fake = FakeBox(lan=[{"mac": M1, "vendor_name": "Sonos, Inc.", "link": "wifi"}])
    async with _client(fake) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices[0].vendor == "Sonos, Inc."


async def test_fetch_network_403_rights_returns_clean_state():
    fake = FakeBox(lan_status=403, lan_error={"success": False, "error_code": "permission_denied"})
    async with _client(fake) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices == []
    assert snapshot.ok is False
    assert snapshot.error == "droits Réseau/DHCP insuffisants"
    assert fake.logins == 1  # pas de relogin inutile


async def test_fetch_network_auth_required_relogs_once():
    class ReAuth(FakeBox):
        def __init__(self):
            super().__init__(lan=[_lan(M1, "Sonos")])
            self.lan_calls = 0

        def __call__(self, request):
            if request.url.path == "/api/v8/lan/browser/pub/":
                self.lan_calls += 1
                if self.lan_calls == 1:
                    return httpx.Response(
                        403, json={"success": False, "error_code": "auth_required"}
                    )
            return super().__call__(request)

    fake = ReAuth()
    async with _client(fake) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.ok is True
    assert fake.logins == 2
    assert [d.mac for d in snapshot.devices] == [M1]


@pytest.mark.parametrize("payload", [{"success": False, "error_code": "unknown"}, "pas du json"])
async def test_fetch_network_unreadable_answer_is_clean(payload):
    class Bad(FakeBox):
        def __call__(self, request):
            if request.url.path == "/api/v8/lan/browser/pub/":
                if isinstance(payload, str):
                    return httpx.Response(200, text=payload)
                return httpx.Response(200, json=payload)
            return super().__call__(request)

    async with _client(Bad()) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.ok is False
    assert snapshot.devices == []
    assert snapshot.error == "réponse réseau illisible"


async def test_fetch_network_offline_returns_clean_state():
    def handler(request):
        raise httpx.ConnectError("boom")

    async with _client(handler) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.ok is False
    assert snapshot.devices == []
    assert snapshot.error == "box injoignable"


def test_network_models_are_serializable_with_an_ipv4_field():
    device = NetworkDevice(M1, "Sonos", "Documentation", "wifi", True, NOW, "192.0.2.1")
    assert json.loads(json.dumps(device.__dict__, default=str))["ip"] == "192.0.2.1"
    assert NetworkSnapshot([device], NOW, True, None).error is None
