from datetime import datetime, timedelta, timezone

from reseau_agent.alerts import AlertTracker
from reseau_agent.collectors.deco import AUTH_ERROR
from reseau_agent.main import DECO_BASELINE_KEY, Deps, maybe_poll_network
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot
from reseau_agent.network import list_devices_for_api
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M1, M2, M5 = "00:53:00:00:00:01", "00:53:00:00:00:02", "00:53:00:00:00:05"

class FakeCollector:
    def __init__(self, snapshot):
        self.snapshot = snapshot
        self.calls = 0
    async def fetch_network(self, now):
        self.calls += 1
        return self.snapshot

class FakeHa:
    async def check(self, now):
        return CheckResult("home_assistant", True, None, {"entities": 0}, now)

class FakeNotifier:
    def __init__(self):
        self.sent = []
    async def send(self, title, message):
        self.sent.append((title, message))
        return True

def _snapshot(devices, ok=True, error=None):
    return NetworkSnapshot(devices, NOW, ok, error)

def _device(mac, name):
    return NetworkDevice(mac, name, None, "wifi", True, NOW)

def make_deps(freebox, deco, notifier=None):
    store = Store(":memory:")
    return Deps(store, FakeHa(), freebox, AlertTracker(store), notifier or FakeNotifier(),
                ["switch.a"], deco=deco), store

async def test_deco_devices_are_merged_into_the_inventory():
    deps, store = make_deps(FakeCollector(_snapshot([_device(M1, "PC")])),
                            FakeCollector(_snapshot([_device(M2, "Tablette")])))
    await maybe_poll_network(deps, NOW, 0.0)
    assert {r["mac"] for r in store.list_network_devices()} == {M1, M2}

async def test_first_deco_poll_is_silent_and_hides_the_new_badge():
    notifier = FakeNotifier()
    deps, store = make_deps(FakeCollector(_snapshot([])),
                            FakeCollector(_snapshot([_device(M2, "Tablette")])), notifier)
    deps.network_baseline_loaded = True
    await maybe_poll_network(deps, NOW, 0.0)
    assert notifier.sent == []
    row = store.conn.execute("SELECT first_seen_at FROM network_devices WHERE mac = ?", (M2,)).fetchone()
    assert row[0] < to_iso(NOW - timedelta(hours=24))
    assert store.get_kv(DECO_BASELINE_KEY) == "1"
    assert list_devices_for_api(store, None, NOW)["devices"][0]["new"] is False

async def test_a_really_new_device_alerts_after_the_baseline():
    notifier = FakeNotifier()
    deco = FakeCollector(_snapshot([_device(M2, "Tablette")]))
    deps, store = make_deps(FakeCollector(_snapshot([])), deco, notifier)
    deps.network_baseline_loaded = True
    await maybe_poll_network(deps, NOW, 0.0)
    deco.snapshot = _snapshot([_device(M2, "Tablette"), _device(M5, "Imprimante")])
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert notifier.sent == [("Nouvel appareil réseau", "Nouvel appareil détecté sur le réseau : Imprimante")]

async def test_deco_auth_error_backs_off_one_hour():
    deco = FakeCollector(_snapshot([], ok=False, error=AUTH_ERROR))
    deps, _ = make_deps(FakeCollector(_snapshot([])), deco)
    await maybe_poll_network(deps, NOW, 0.0)
    assert deps.deco_network_next_at == 3600.0
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert deco.calls == 1

async def test_freebox_rights_error_does_not_block_the_deco():
    freebox = FakeCollector(_snapshot([], ok=False, error="droits Réseau/DHCP insuffisants"))
    deco = FakeCollector(_snapshot([]))
    deps, _ = make_deps(freebox, deco)
    await maybe_poll_network(deps, NOW, 0.0)
    assert deps.freebox_network_next_at == 3600.0
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert freebox.calls == 1 and deco.calls == 2

async def test_crashing_deco_does_not_stop_the_freebox():
    class Crashing:
        async def fetch_network(self, now):
            raise RuntimeError("boom")
    deps, store = make_deps(FakeCollector(_snapshot([_device(M1, "PC")])), Crashing())
    await maybe_poll_network(deps, NOW, 0.0)
    assert {r["mac"] for r in store.list_network_devices()} == {M1}
