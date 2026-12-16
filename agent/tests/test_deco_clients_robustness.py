from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import UNREADABLE_ERROR, DecoCollector
from reseau_agent.models import NetworkSnapshot

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)


async def test_fetch_network_null_result_is_unreadable_and_clears_the_session():
    fake = FakeDeco()
    fake.result_null_once = True
    async with httpx.AsyncClient(transport=httpx.MockTransport(fake)) as http:
        deco = DecoCollector("http://deco", "secret", http)
        snapshot = await deco.fetch_network(NOW)
        assert deco._id is None
    assert snapshot == NetworkSnapshot([], NOW, False, UNREADABLE_ERROR)
