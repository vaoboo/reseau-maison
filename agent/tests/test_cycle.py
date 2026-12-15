import asyncio
from datetime import datetime, timedelta, timezone

import logging

import httpx

from reseau_agent.alerts import AlertTracker
from reseau_agent.main import (
    Deps, format_duration, run_cycle, seconds_until_next_run, setup_logging,
)
from reseau_agent.models import CheckResult
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

T0 = datetime(2026, 1, 1, 12, 0, tzinfo=timezone.utc)


class FakeHa:
    def __init__(self):
        self.up = True
        self.last_states = None

    async def check(self, now):
        if self.up:
            self.last_states = [{"entity_id": "switch.a", "state": "on"}]
            return CheckResult("home_assistant", True, None, {"entities": 1}, now)
        self.last_states = None
        return CheckResult("home_assistant", False, "injoignable", {}, now)


class FakeFreebox:
    async def check(self, now):
        return CheckResult("freebox", True, None, {"down_mbps": 1.0, "up_mbps": 1.0}, now)


class FakeNotifier:
    def __init__(self, ok=True):
        self.ok = ok
        self.sent = []

    async def send(self, title, message):
        self.sent.append((title, message))
        return self.ok


def make_deps(notifier=None):
    store = Store(":memory:")
    ha = FakeHa()
    deps = Deps(store, ha, FakeFreebox(), AlertTracker(store), notifier or FakeNotifier(), ["switch.a"])
    return deps, ha


async def test_run_cycle_records_four_components():
    deps, _ = make_deps()
    await run_cycle(deps, T0)
    latest = deps.store.latest()
    assert set(latest) == {"freebox", "home_assistant", "tapo", "agent"}
    assert latest["agent"].ok and latest["agent"].detail is None
    assert latest["tapo"].metrics == {"online": 1, "total": 1, "offline_ids": []}


class FakeDeviceDetails:
    """VAO-50/52 : registre Home Assistant déjà lu, sans appel réseau pendant le cycle."""

    def __init__(self, rows=None):
        self.rows = dict(rows or {})

    async def lookup_details(self, entity_ids):
        return dict(self.rows), True

    def snapshot(self):
        return dict(self.rows), True


async def _ha_with_states(ha, states):
    async def check(now):
        ha.last_states = list(states)
        return CheckResult("home_assistant", True, None, {"entities": len(states)}, now)
    ha.check = check


async def test_run_cycle_records_meross_component_with_label():
    deps, ha = make_deps()
    await _ha_with_states(ha, [{"entity_id": "switch.prise", "state": "on"}])
    deps.device_details = FakeDeviceDetails(
        {"switch.prise": ("dev1", "Prise bureau", "Meross")}
    )
    await run_cycle(deps, T0)
    latest = deps.store.latest()
    assert "meross:switch.prise" in latest
    comp = latest["meross:switch.prise"]
    assert comp.ok is True
    assert comp.label == "Prise bureau"
    assert comp.metrics == {"entities": 1, "unavailable": 0}
    assert deps.store.conn.execute(
        "SELECT label FROM components WHERE code = ?", ("meross:switch.prise",)
    ).fetchone()[0] == "Prise bureau"


async def test_run_cycle_closes_meross_outage_when_device_disappears():
    deps, ha = make_deps()
    await _ha_with_states(ha, [{"entity_id": "switch.prise", "state": "unavailable"}])
    deps.device_details = FakeDeviceDetails(
        {"switch.prise": ("dev1", "Prise bureau", "Meross")}
    )
    await run_cycle(deps, T0)
    code = "meross:switch.prise"
    row = deps.store.conn.execute(
        "SELECT ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (None, None)

    deps.device_details = FakeDeviceDetails()
    t1 = T0 + timedelta(minutes=1)
    await run_cycle(deps, t1)
    row = deps.store.conn.execute(
        "SELECT ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(t1), "device_removed")
    assert code not in deps.store.latest()


async def test_run_cycle_opens_ha_outage_only_after_second_cycle():
    deps, ha = make_deps()
    await _ha_with_states(ha, [{"entity_id": "camera.cam", "state": "unavailable"}])
    deps.device_details = FakeDeviceDetails({"camera.cam": ("dev1", "Caméra", "X")})
    code = "ha:dev1"

    await run_cycle(deps, T0)
    assert deps.store.conn.execute(
        "SELECT 1 FROM component_outages WHERE component = ?", (code,)
    ).fetchone() is None
    assert deps.store.latest()[code].ok is True  # anti-clignotement

    await run_cycle(deps, T0 + timedelta(minutes=1))
    row = deps.store.conn.execute(
        "SELECT started_at, ended_at FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(T0 + timedelta(minutes=1)), None)
    assert deps.store.latest()[code].ok is False


async def test_run_cycle_closes_ha_outage_immediately_on_recovery():
    deps, ha = make_deps()
    await _ha_with_states(ha, [{"entity_id": "camera.cam", "state": "unavailable"}])
    deps.device_details = FakeDeviceDetails({"camera.cam": ("dev1", "Caméra", "X")})
    await run_cycle(deps, T0)
    await run_cycle(deps, T0 + timedelta(minutes=1))
    code = "ha:dev1"

    await _ha_with_states(ha, [{"entity_id": "camera.cam", "state": "on"}])
    t2 = T0 + timedelta(minutes=2)
    await run_cycle(deps, t2)
    row = deps.store.conn.execute(
        "SELECT ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(t2), "recovered")


async def test_run_cycle_closes_ha_outage_when_device_is_removed():
    deps, ha = make_deps()
    await _ha_with_states(ha, [{"entity_id": "camera.cam", "state": "unavailable"}])
    deps.device_details = FakeDeviceDetails({"camera.cam": ("dev1", "Caméra", "X")})
    await run_cycle(deps, T0)
    await run_cycle(deps, T0 + timedelta(minutes=1))
    code = "ha:dev1"

    deps.device_details = FakeDeviceDetails()
    t2 = T0 + timedelta(minutes=2)
    await run_cycle(deps, t2)
    row = deps.store.conn.execute(
        "SELECT ended_at, end_reason FROM component_outages WHERE component = ?", (code,)
    ).fetchone()
    assert tuple(row) == (to_iso(t2), "device_removed")
    assert code not in deps.store.latest()


async def test_run_cycle_tapo_unknown_when_ha_down():
    deps, ha = make_deps()
    ha.up = False
    await run_cycle(deps, T0)
    tapo = deps.store.latest()["tapo"]
    assert not tapo.ok
    assert tapo.detail == "inconnu (Home Assistant injoignable)"
    assert tapo.metrics == {"online": 0, "total": 1}


async def test_run_cycle_sends_down_alert_once_after_threshold():
    notifier = FakeNotifier()
    deps, ha = make_deps(notifier)
    ha.up = False
    for minutes in range(0, 64):
        await run_cycle(deps, T0 + timedelta(minutes=minutes))
    assert notifier.sent == [
        ("Home Assistant hors ligne", "Home Assistant est hors ligne depuis 1 h"),
    ]
    ha.up = True
    await run_cycle(deps, T0 + timedelta(minutes=64))
    assert notifier.sent[1] == (
        "Home Assistant de nouveau en ligne", "Home Assistant est de nouveau en ligne")
    await run_cycle(deps, T0 + timedelta(minutes=65))
    assert len(notifier.sent) == 2


async def test_run_cycle_keeps_alert_pending_when_ntfy_fails():
    notifier = FakeNotifier(ok=False)
    deps, ha = make_deps(notifier)
    ha.up = False
    for minutes in range(0, 62):
        await run_cycle(deps, T0 + timedelta(minutes=minutes))
    assert len(notifier.sent) == 2  # retried on the next cycle
    notifier.ok = True
    await run_cycle(deps, T0 + timedelta(minutes=62))
    await run_cycle(deps, T0 + timedelta(minutes=63))
    assert len(notifier.sent) == 3


class ExplodingFreebox:
    async def check(self, now):
        raise RuntimeError("boom")


async def test_run_cycle_isolates_a_crashing_collector(caplog):
    deps, _ = make_deps()
    deps.freebox = ExplodingFreebox()
    caplog.set_level(logging.ERROR)
    await run_cycle(deps, T0)
    latest = deps.store.latest()
    assert set(latest) == {"freebox", "home_assistant", "tapo", "agent"}
    assert (latest["freebox"].ok, latest["freebox"].detail) == (False, "erreur")
    assert latest["home_assistant"].ok and latest["tapo"].ok
    assert "boom" in caplog.text
    assert deps.tracker.update(T0 + timedelta(minutes=1), True) is None  # tracker was fed


async def test_run_cycle_crashing_ha_counts_as_down_and_tapo_unknown():
    deps, ha = make_deps()

    async def boom(now):
        raise RuntimeError("x")

    ha.check = boom
    await run_cycle(deps, T0)
    latest = deps.store.latest()
    assert (latest["home_assistant"].ok, latest["home_assistant"].detail) == (False, "erreur")
    assert latest["tapo"].detail == "inconnu (Home Assistant injoignable)"


def test_format_duration():
    assert format_duration(timedelta(minutes=45, seconds=20)) == "45 min"
    assert format_duration(timedelta(minutes=60)) == "1 h"
    assert format_duration(timedelta(minutes=65)) == "1 h 05"
    assert format_duration(timedelta(hours=3, minutes=20)) == "3 h 20"


def test_seconds_until_next_run_before_and_after_3am():
    assert seconds_until_next_run(datetime(2026, 1, 1, 1, 0)) == 2 * 3600
    assert seconds_until_next_run(datetime(2026, 1, 1, 4, 0)) == 23 * 3600
    assert seconds_until_next_run(datetime(2026, 1, 1, 3, 0)) == 24 * 3600


async def test_ntfy_topic_never_logged(caplog):
    from reseau_agent.notify import NtfyNotifier

    setup_logging()
    caplog.set_level(logging.INFO)
    transport = httpx.MockTransport(lambda request: httpx.Response(200))
    async with httpx.AsyncClient(transport=transport) as http:
        assert await NtfyNotifier("https://ntfy.sh", "SECRET-TOPIC", http).send("t", "m")
    assert "SECRET-TOPIC" not in caplog.text


class RecordingStore(Store):
    def __init__(self):
        super().__init__(":memory:")
        self.calls = []

    def record_cycle(self, now, results, speed=None, entities=None):
        self.calls.append((speed, entities))
        super().record_cycle(now, results, speed, entities)


def make_recording_deps(exclude=None):
    store = RecordingStore()
    ha = FakeHa()
    deps = Deps(store, ha, FakeFreebox(), AlertTracker(store), FakeNotifier(), ["switch.a"],
                entity_exclude=exclude or [])
    return deps, ha


async def test_cycle_passes_entities_and_speed_to_the_store():
    deps, ha = make_recording_deps(exclude=["switch.hidden*"])
    ha.up = True
    original = ha.check

    async def check(now):
        result = await original(now)
        ha.last_states.append({"entity_id": "switch.hidden1", "state": "on"})
        return result

    ha.check = check
    await run_cycle(deps, T0)
    speed, entities = deps.store.calls[0]
    assert (speed.rate_down_mbps, speed.rate_up_mbps) == (1.0, 1.0)
    assert [e.entity_id for e in entities] == ["switch.a"]


async def test_cycle_with_home_assistant_down_passes_no_entities_and_records_the_outage():
    deps, ha = make_recording_deps()
    ha.up = False
    await run_cycle(deps, T0)
    assert deps.store.calls[0][1] is None
    assert not deps.store.latest()["home_assistant"].ok
    assert deps.store.latest()["tapo"].detail == "inconnu (Home Assistant injoignable)"


async def test_down_alert_still_sent_once_after_60_minutes():
    notifier = FakeNotifier()
    deps, ha = make_deps(notifier)
    ha.up = False
    for minutes in range(0, 120):
        await run_cycle(deps, T0 + timedelta(minutes=minutes))
    assert [t for t, _ in notifier.sent] == ["Home Assistant hors ligne"]


async def test_startup_calls_start_observation_once(tmp_path, monkeypatch):
    from reseau_agent import main as main_mod
    from reseau_agent.config import Config

    calls = []
    monkeypatch.setattr(Store, "start_observation", lambda self, now: calls.append(now))

    class FakeServer:
        def __init__(self, config):
            pass

        async def serve(self):
            assert len(calls) == 1  # already called before the loops/server run

    async def noop(*args):
        return None

    monkeypatch.setattr(main_mod.uvicorn, "Server", FakeServer)
    monkeypatch.setattr(main_mod, "collect_loop", noop)
    monkeypatch.setattr(main_mod, "purge_loop", noop)
    monkeypatch.setattr(main_mod, "preload_devices", noop)  # VAO-12 : aucun appel réel
    cfg = Config("127.0.0.1", 1, "t", "http://ha", "h", ["switch.a"], "fb", "id", "ft", "topic",
                 db_path=str(tmp_path / "r.db"))
    await main_mod.serve(cfg)
    assert len(calls) == 1


async def test_status_endpoint_still_reads_latest_state():
    from fastapi.testclient import TestClient
    from reseau_agent.api import create_app

    deps, _ = make_deps()
    await run_cycle(deps, T0)

    async def no_states():
        return []

    client = TestClient(create_app("tok", deps.store.latest, no_states))
    body = client.get("/status", headers={"Authorization": "Bearer tok"}).json()
    assert {c["id"] for c in body["components"]} == {"freebox", "home_assistant", "tapo", "agent"}


async def test_storage_failure_does_not_block_the_down_alert():
    notifier = FakeNotifier()
    deps, ha = make_recording_deps()
    deps.notifier = notifier
    ha.up = False

    def boom(*args, **kwargs):
        raise RuntimeError("disk full")

    deps.store.record_cycle = boom
    for minutes in range(0, 62):
        await run_cycle(deps, T0 + timedelta(minutes=minutes))
    assert [t for t, _ in notifier.sent] == ["Home Assistant hors ligne"]


# --- VAO-11 : le cycle de 60 s ne lit pas les appareils ---------------------------------------------

async def test_cycle_makes_no_template_call():
    from reseau_agent.collectors.home_assistant import HomeAssistantClient

    paths = []

    def handler(request):
        paths.append((request.method, request.url.path))
        return httpx.Response(200, json=[{"entity_id": "switch.a", "state": "on"}])

    store = Store(":memory:")
    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as http:
        ha = HomeAssistantClient("http://ha", "tok", http)
        deps = Deps(store, ha, FakeFreebox(), AlertTracker(store), FakeNotifier(), ["switch.a"])
        await run_cycle(deps, T0)
    assert paths == [("GET", "/api/states")]


async def test_serve_wires_the_device_cache_into_the_api(tmp_path, monkeypatch):
    from reseau_agent import main as main_mod
    from reseau_agent.config import Config
    from reseau_agent.devices import DeviceCache

    seen = {}
    real_create_app = main_mod.create_app

    def spy_create_app(*args, **kwargs):
        seen.update(kwargs)
        return real_create_app(*args, **kwargs)

    class FakeServer:
        def __init__(self, config):
            pass

        async def serve(self):
            return None

    async def noop(*args):
        return None

    monkeypatch.setattr(main_mod, "create_app", spy_create_app)
    monkeypatch.setattr(main_mod.uvicorn, "Server", FakeServer)
    monkeypatch.setattr(main_mod, "collect_loop", noop)
    monkeypatch.setattr(main_mod, "purge_loop", noop)
    monkeypatch.setattr(main_mod, "preload_devices", noop)  # VAO-12 : aucun appel réel
    cfg = Config("127.0.0.1", 1, "t", "http://ha", "h", ["switch.a"], "fb", "id", "ft", "topic",
                 db_path=str(tmp_path / "r.db"))
    await main_mod.serve(cfg)
    assert isinstance(getattr(seen.get("get_devices"), "__self__", None), DeviceCache)


# --- VAO-12 : préchargement des appareils au démarrage ------------------------------------------------

async def test_serve_preloads_devices_and_cancels_at_shutdown(tmp_path, monkeypatch):
    from reseau_agent import main as main_mod
    from reseau_agent.collectors.home_assistant import DEVICES_BACKGROUND_TIMEOUT_SECONDS
    from reseau_agent.config import Config
    from reseau_agent.devices import DeviceCache

    seen, state = {}, {"closed": 0}
    started = asyncio.Event()
    real_create_app = main_mod.create_app

    def spy_create_app(*args, **kwargs):
        seen.update(kwargs)
        return real_create_app(*args, **kwargs)

    async def fake_preload(cache):
        state["cache"] = cache
        started.set()
        try:
            await asyncio.Event().wait()
        except asyncio.CancelledError:
            state["cancelled"] = True
            raise

    async def spy_aclose(self):
        state["closed"] += 1

    class FakeServer:
        def __init__(self, config):
            pass

        async def serve(self):
            await asyncio.wait_for(started.wait(), 1.0)  # le préchargement tourne pendant le service

    async def noop(*args):
        return None

    monkeypatch.setattr(main_mod, "create_app", spy_create_app)
    monkeypatch.setattr(main_mod.uvicorn, "Server", FakeServer)
    monkeypatch.setattr(main_mod, "collect_loop", noop)
    monkeypatch.setattr(main_mod, "purge_loop", noop)
    monkeypatch.setattr(main_mod, "preload_devices", fake_preload)
    monkeypatch.setattr(DeviceCache, "aclose", spy_aclose)
    cfg = Config("127.0.0.1", 1, "t", "http://ha", "h", ["switch.a"], "fb", "id", "ft", "topic",
                 db_path=str(tmp_path / "r.db"))
    await main_mod.serve(cfg)
    cache = state["cache"]
    assert cache is seen["get_devices"].__self__
    assert state.get("cancelled") and state["closed"] == 1
    fetch = cache._fetch
    assert fetch.func.__name__ == "fetch_devices"
    assert fetch.keywords == {"timeout": DEVICES_BACKGROUND_TIMEOUT_SECONDS}


async def test_preload_devices_calls_the_cache_preload():
    from reseau_agent.main import preload_devices

    calls = []

    class FakeCache:
        async def preload(self):
            calls.append(1)

    await preload_devices(FakeCache())
    assert calls == [1]
