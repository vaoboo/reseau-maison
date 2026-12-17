from datetime import datetime, timezone

from reseau_agent.main import Deps, maybe_poll_network
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot
from reseau_agent.network import list_devices_for_api
from reseau_agent.alerts import AlertTracker
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)

class FakeCollector:
    def __init__(self, snapshot):
        self.snapshot = snapshot
    async def fetch_network(self, now):
        return self.snapshot

class FakeHa:
    async def check(self, now):
        return CheckResult("home_assistant", True, None, {}, now)

class FakeFreebox:
    async def check(self, now):
        return CheckResult("freebox", True, None, {}, now)

class FakeNotifier:
    async def send(self, title, message):
        return True

async def test_network_payload_lists_each_polled_source():
    store = Store(":memory:")
    deps = Deps(store, FakeHa(), FakeFreebox(), AlertTracker(store), FakeNotifier(), ["switch.a"],
                deco=FakeCollector(NetworkSnapshot([], NOW, False, "Deco injoignable")))
    deps.freebox = FakeCollector(NetworkSnapshot(
        [NetworkDevice("00:53:00:00:00:01", "PC", None, "wired", True, NOW)], NOW, True, None))
    await maybe_poll_network(deps, NOW, 0.0)
    payload = list_devices_for_api(store, None, NOW)
    assert payload["sources"] == [
        {"name": "freebox", "ok": True, "error": None, "polled_at": to_iso(NOW)},
        {"name": "deco", "ok": False, "error": "Deco injoignable", "polled_at": to_iso(NOW)},
    ]
    assert payload["available"] is True
    assert payload["devices"][0]["mac"] == "00:53:00:00:00:01"
    assert payload["devices"][0]["ip"] is None
