import logging

import httpx
import pytest

from reseau_agent.collectors.deco import DecoAuthError, DecoCollector
from fake_deco import FakeDeco

def _client(fake):
    return httpx.AsyncClient(transport=httpx.MockTransport(fake))

async def test_login_sends_the_password_and_installs_the_aes_key():
    fake = FakeDeco()
    async with _client(fake) as http:
        await DecoCollector("http://deco", "secret", http)._login()
    assert fake.id is not None
    assert fake.aes_key is not None and len(fake.aes_key) == 16

async def test_accented_password_is_sent_as_utf8():
    fake = FakeDeco(password="sécret")
    async with _client(fake) as http:
        await DecoCollector("http://deco", "sécret", http)._login()
    assert fake.id is not None

async def test_wrong_password_raises_auth_error():
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        with pytest.raises(DecoAuthError):
            await DecoCollector("http://deco", "secret", http)._login()

async def test_request_sends_a_signed_encrypted_payload_and_reads_the_reply():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    async with _client(fake) as http:
        deco = DecoCollector("http://deco", "secret", http)
        await deco._login()
        assert await deco._request("admin/client", "client_list", {"operation": "read", "params": {"device_mac": "default"}}) == {
            "error_code": 0,
            "result": {"client_list": [{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}]},
        }

async def test_password_is_never_logged(caplog):
    caplog.set_level(logging.DEBUG)
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        with pytest.raises(DecoAuthError):
            await DecoCollector("http://deco", "SECRET-PW", http)._login()
    assert "SECRET-PW" not in caplog.text
