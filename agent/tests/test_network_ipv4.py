from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import DecoCollector
from reseau_agent.collectors.freebox import FreeboxCollector
from reseau_agent.collectors.mac import ipv4
from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.network import merge_snapshots

NOW = datetime(2026, 12, 17, 10, 0, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"


def test_ipv4_accepts_only_ipv4_text():
    assert ipv4("192.0.2.42") == "192.0.2.42"
    assert ipv4(" 192.0.2.42 ") == "192.0.2.42"
    assert ipv4("2001:db8::1") is None   # jamais IPv6
    assert ipv4("pas-une-ip") is None
    assert ipv4(None) is None


class FakeBox:
    def __init__(self, lan=None, leases=None):
        self.lan, self.leases = lan or [], leases or []

    def __call__(self, request):
        path = request.url.path
        if path == "/api_version":
            return httpx.Response(200, json={"api_base_url": "/api/", "api_version": "8.0"})
        if path == "/api/v8/login/" and request.method == "GET":
            return httpx.Response(200, json={"success": True, "result": {"challenge": "c"}})
        if path == "/api/v8/login/session/":
            return httpx.Response(200, json={"success": True, "result": {"session_token": "s"}})
        if path == "/api/v8/lan/browser/pub/":
            return httpx.Response(200, json={"success": True, "result": self.lan})
        if path == "/api/v8/dhcp/dynamic_lease/":
            return httpx.Response(200, json={"success": True, "result": self.leases})
        return httpx.Response(404)


async def test_freebox_keeps_the_lan_ipv4():
    lan = [{"mac": M1, "hostname": "Cam", "link": "wifi", "primary_addr": "192.0.2.42"}]
    async with httpx.AsyncClient(transport=httpx.MockTransport(FakeBox(lan))) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices[0].ip == "192.0.2.42"


async def test_freebox_dhcp_lease_ip_wins_over_the_lan_one():
    lan = [{"mac": M1, "hostname": "Cam", "link": "wifi", "primary_addr": "192.0.2.42"}]
    leases = [{"mac": M1, "hostname": "cam", "ip": "192.0.2.43"}]
    async with httpx.AsyncClient(transport=httpx.MockTransport(FakeBox(lan, leases))) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices[0].ip == "192.0.2.43"


async def test_freebox_drops_ipv6_and_garbage():
    lan = [{"mac": M1, "hostname": "Cam", "primary_addr": "2001:db8::1"}]
    async with httpx.AsyncClient(transport=httpx.MockTransport(FakeBox(lan))) as http:
        snapshot = await FreeboxCollector("box.example", "app", "tok", http).fetch_network(NOW)
    assert snapshot.devices[0].ip is None


async def test_deco_keeps_the_client_ipv4():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon", "ip": "192.0.2.50"}])
    async with httpx.AsyncClient(transport=httpx.MockTransport(fake)) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.devices[0].ip == "192.0.2.50"


def _dev(ip=None):
    return NetworkDevice(M1, "X", None, "wired", True, NOW, ip)


def test_merge_takes_the_first_non_empty_ip():
    merged = merge_snapshots([NetworkSnapshot([_dev("192.0.2.1")], NOW, True, None),
                              NetworkSnapshot([_dev("192.0.2.2")], NOW, True, None)], NOW)
    assert merged.devices[0].ip == "192.0.2.1"


def test_merge_completes_a_missing_ip():
    merged = merge_snapshots([NetworkSnapshot([_dev()], NOW, True, None),
                              NetworkSnapshot([_dev("192.0.2.2")], NOW, True, None)], NOW)
    assert merged.devices[0].ip == "192.0.2.2"
