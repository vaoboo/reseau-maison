from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import UNREADABLE_ERROR, UNREACHABLE_ERROR, DecoCollector
from reseau_agent.models import NetworkSnapshot

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)


def _client(handler):
    return httpx.AsyncClient(transport=httpx.MockTransport(handler))


async def test_fetch_network_non_object_body_is_unreadable_and_clears_the_session():
    fake = FakeDeco()
    fake.non_object_body = True
    async with _client(fake) as http:
        deco = DecoCollector("http://deco", "secret", http)
        snapshot = await deco.fetch_network(NOW)
        assert deco._id is None
    assert snapshot == NetworkSnapshot([], NOW, False, UNREADABLE_ERROR)


async def test_fetch_network_invalid_url_is_unreachable():
    async with _client(lambda request: httpx.Response(404)) as http:
        deco = DecoCollector("http://deco:notaport", "secret", http)
        snapshot = await deco.fetch_network(NOW)
    assert snapshot == NetworkSnapshot([], NOW, False, UNREACHABLE_ERROR)
