"""VAO-61 : le firmware réel exige params.device_mac dans la requête client_list.

Forme observée sur le vrai S1900 (2026-12-16, données synthétiques ici) :
sans `params`, réponse chiffrée `{"error_code": -1, "result": {"success": false}}` ;
avec `{"operation": "read", "params": {"device_mac": "default"}}`,
réponse `{"error_code": 0, "result": {"client_list": [...]}}`.
"""
import json
from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import DecoCollector

NOW = datetime(2026, 12, 16, 3, 0, tzinfo=timezone.utc)


class StrictFakeDeco(FakeDeco):
    """Comme le firmware réel : refuse une requête client_list sans params."""

    def __call__(self, request: httpx.Request) -> httpx.Response:
        if request.url.path == "/admin/client" and request.url.params.get("form") == "client_list":
            self.client_calls += 1
            fields = dict(p.split("=", 1) for p in request.content.decode().split("&"))
            payload = json.loads(self._decrypt_aes(fields["data"]))
            if payload != {"operation": "read", "params": {"device_mac": "default"}}:
                body = {"error_code": -1, "result": {"success": False}}
                return httpx.Response(200, text=self._encrypt_aes(json.dumps(body)))
            body = {"error_code": 0, "result": {"client_list": self.clients}}
            return httpx.Response(200, text=self._encrypt_aes(json.dumps(body)))
        return super().__call__(request)


async def test_fetch_network_asks_client_list_with_device_mac_default():
    fake = StrictFakeDeco(clients=[
        {"mac": "AA-BB-CC-DD-EE-01", "name": "Salon", "online": True, "connection_type": "band5"},
        {"mac": "AA-BB-CC-DD-EE-02", "name": "PC", "online": False, "connection_type": "wired"},
    ])
    async with httpx.AsyncClient(transport=httpx.MockTransport(fake)) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.ok is True and snapshot.error is None
    assert [(d.mac, d.hostname, d.link, d.online) for d in snapshot.devices] == [
        ("AA:BB:CC:DD:EE:01", "Salon", "wifi", True),
        ("AA:BB:CC:DD:EE:02", "PC", "wired", False),
    ]
