from datetime import datetime, timedelta, timezone

import logging

import httpx

from reseau_agent.alerts import AlertTracker
from reseau_agent.main import (
    Deps, format_duration, run_cycle, seconds_until_next_run, setup_logging,
)
from reseau_agent.models import CheckResult
from reseau_agent.store import Store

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
    assert latest["tapo"].metrics == {"online": 1, "total": 1}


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
