import base64
from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import AUTH_ERROR, UNREADABLE_ERROR, UNREACHABLE_ERROR, DecoCollector

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M1, M2 = "00:53:00:00:00:01", "00:53:00:00:00:02"

def _client(fake):
    return httpx.AsyncClient(transport=httpx.MockTransport(fake))

async def test_fetch_network_parses_clients_and_keeps_the_ipv4():
    fake = FakeDeco(clients=[
        {"mac": "AA-BB-CC-DD-EE-01", "name": "Salon", "online": True, "connection_type": "band5", "ip": "192.0.2.50"},
        {"mac": "AA-BB-CC-DD-EE-02", "name": "PC", "online": False, "connection_type": "wired", "ip": "192.0.2.51"},
    ])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.ok is True and snapshot.error is None
    assert [(d.mac, d.hostname, d.link, d.online) for d in snapshot.devices] == [
        ("AA:BB:CC:DD:EE:01", "Salon", "wifi", True),
        ("AA:BB:CC:DD:EE:02", "PC", "wired", False),
    ]
    assert [d.ip for d in snapshot.devices] == ["192.0.2.50", "192.0.2.51"]

async def test_fetch_network_skips_rows_without_a_valid_mac():
    fake = FakeDeco(clients=[{"mac": "pas-une-mac", "name": "X"}, {"name": "Y"}])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.devices == [] and snapshot.ok is True

async def test_fetch_network_decodes_base64_names_and_falls_back():
    encoded = base64.b64encode("Bureau".encode()).decode()
    fake = FakeDeco(clients=[
        {"mac": "AA-BB-CC-DD-EE-01", "name": encoded},
        {"mac": "AA-BB-CC-DD-EE-02", "name": "TV5"},
    ])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert [d.hostname for d in snapshot.devices] == ["Bureau", "TV5"]

async def test_fetch_network_relogs_once_on_expired_session():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    fake.expire_once = True
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.ok is True and fake.client_calls == 2

async def test_fetch_network_wrong_password_is_clean():
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.devices, snapshot.error) == (False, [], AUTH_ERROR)

async def test_fetch_network_unreachable_is_clean():
    def handler(request):
        raise httpx.ConnectError("boom")
    async with _client(handler) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.devices, snapshot.error) == (False, [], UNREACHABLE_ERROR)

async def test_fetch_network_timeout_is_clean():
    def handler(request):
        raise httpx.TimeoutException("slow")
    async with _client(handler) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.error) == (False, UNREACHABLE_ERROR)

async def test_fetch_network_empty_body_is_readable_error_and_clears_the_session():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    fake.empty_body = True
    async with _client(fake) as http:
        deco = DecoCollector("http://deco", "secret", http)
        snapshot = await deco.fetch_network(NOW)
        assert deco._id is None
    assert (snapshot.ok, snapshot.error) == (False, UNREADABLE_ERROR)
