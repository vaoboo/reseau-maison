"""VAO-11 : appareil Home Assistant de chaque entité (POST /api/template) et cache mémoire."""
import asyncio
import functools
import json
import logging
import time

import httpx
import pytest

from reseau_agent.collectors.home_assistant import (
    DEVICES_BACKGROUND_TIMEOUT_SECONDS,
    DEVICES_TEMPLATE,
    DEVICES_TIMEOUT_SECONDS,
    HaUnreachable,
    HomeAssistantClient,
    parse_devices,
)
from reseau_agent.devices import LOOKUP_WAIT_SECONDS, DeviceCache

HA_URL = "http://ha-prive.example:8123"
HA_TOKEN = "jeton-tres-secret"


def _client(handler) -> httpx.AsyncClient:
    return httpx.AsyncClient(transport=httpx.MockTransport(handler))


# --- parse_devices : lecture de la réponse du modèle --------------------------------------------


def test_parse_devices_reads_rows():
    text = json.dumps([
        ["binary_sensor.camera_garage_motion", "dev1", None, "C200 garage"],
        ["button.camera_garage_pan_left", "dev1", None, "C200 garage"],
    ])
    assert parse_devices(text) == {
        "binary_sensor.camera_garage_motion": ("dev1", "C200 garage"),
        "button.camera_garage_pan_left": ("dev1", "C200 garage"),
    }


def test_parse_devices_entity_without_device_gives_none():
    text = json.dumps([["sun.sun", None, None, None], ["zone.home", "", None, None]])
    assert parse_devices(text) == {"sun.sun": (None, None), "zone.home": (None, None)}


def test_parse_devices_name_by_user_wins_over_name():
    text = json.dumps([["switch.prise", "dev2", "Prise du bureau", "P110"]])
    assert parse_devices(text) == {"switch.prise": ("dev2", "Prise du bureau")}


def test_parse_devices_blank_name_by_user_falls_back_to_name():
    text = json.dumps([["switch.a", "d", "  ", "P110"], ["switch.b", "d2", None, ""]])
    assert parse_devices(text) == {"switch.a": ("d", "P110"), "switch.b": ("d2", None)}


def test_parse_devices_skips_malformed_rows():
    text = json.dumps([
        "junk", None, ["trop", "court"], [3, "d", None, "n"],
        ["light.ok", "d", 5, ["pas", "un", "nom"]],
    ])
    assert parse_devices(text) == {"light.ok": ("d", None)}


@pytest.mark.parametrize("text", ["", "pas du json", "{\"a\": 1}", "42", "null"])
def test_parse_devices_rejects_unreadable_answer(text):
    with pytest.raises(ValueError):
        parse_devices(text)


def test_template_reads_device_id_and_both_names():
    assert "device_id(" in DEVICES_TEMPLATE
    assert "name_by_user" in DEVICES_TEMPLATE and "'name'" in DEVICES_TEMPLATE
    assert "to_json" in DEVICES_TEMPLATE


# --- fetch_devices : un seul POST /api/template --------------------------------------------------


async def test_fetch_devices_posts_the_template_with_token():
    seen = []

    def handler(request: httpx.Request) -> httpx.Response:
        seen.append(request)
        return httpx.Response(200, text=json.dumps([["switch.a", "d", None, "Prise"]]),
                              headers={"content-type": "text/plain"})

    async with _client(handler) as http:
        ha = HomeAssistantClient(HA_URL + "/", HA_TOKEN, http)
        assert await ha.fetch_devices() == {"switch.a": ("d", "Prise")}
    assert len(seen) == 1
    req = seen[0]
    assert req.method == "POST" and req.url.path == "/api/template"
    assert req.headers["Authorization"] == f"Bearer {HA_TOKEN}"
    assert json.loads(req.content) == {"template": DEVICES_TEMPLATE}


@pytest.mark.parametrize("status", [401, 403, 500])
async def test_fetch_devices_raises_on_http_error(status):
    async with _client(lambda r: httpx.Response(status, text="Unauthorized")) as http:
        ha = HomeAssistantClient(HA_URL, HA_TOKEN, http)
        with pytest.raises(HaUnreachable) as info:
            await ha.fetch_devices()
    assert info.value.status_code == status


async def test_fetch_devices_logs_template_error_detail_without_token(caplog):
    body = json.dumps({"message": "TemplateError: 'device_attr' is undefined"})

    def handler(request):
        return httpx.Response(400, text=body, headers={"content-type": "application/json"})

    async with _client(handler) as http:
        ha = HomeAssistantClient(HA_URL, HA_TOKEN, http)
        with pytest.raises(HaUnreachable) as info:
            await ha.fetch_devices()
    assert info.value.status_code == 400
    assert "400" in caplog.text and "device_attr" in caplog.text
    assert HA_TOKEN not in caplog.text


async def test_fetch_devices_raises_on_timeout():
    def handler(request):
        raise httpx.ReadTimeout("slow")

    async with _client(handler) as http:
        with pytest.raises(HaUnreachable):
            await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices()


async def test_fetch_devices_raises_on_unreadable_answer():
    async with _client(lambda r: httpx.Response(200, text="TemplateError: boom")) as http:
        with pytest.raises(HaUnreachable):
            await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices()


# --- DeviceCache : horloge simulée -----------------------------------------------------------------


class Clock:
    def __init__(self):
        self.t = 1000.0

    def __call__(self) -> float:
        return self.t


class FakeFetch:
    def __init__(self, *results):
        self.results = list(results)
        self.calls = 0

    async def __call__(self):
        self.calls += 1
        r = self.results.pop(0) if len(self.results) > 1 else self.results[0]
        if isinstance(r, BaseException):
            raise r
        return dict(r)


A = {"switch.a": ("d1", "Prise"), "sun.sun": (None, None)}
B = {"switch.a": ("d1", "Prise renommée"), "sun.sun": (None, None), "light.new": ("d2", "Lampe")}


async def test_cache_first_lookup_reads_devices():
    fetch, clock = FakeFetch(A), Clock()
    cache = DeviceCache(fetch, now=clock)
    assert await cache.lookup(["switch.a", "sun.sun"]) == (A, True)
    assert fetch.calls == 1


async def test_cache_keeps_result_for_ten_minutes():
    fetch, clock = FakeFetch(A, B), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 599
    assert await cache.lookup(["switch.a"]) == (A, True)
    assert fetch.calls == 1
    clock.t += 1
    assert await cache.lookup(["switch.a"]) == (B, True)
    assert fetch.calls == 2


async def test_cache_unknown_entity_rereads_at_most_once_a_minute():
    fetch, clock = FakeFetch(A, A, B), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 30
    # inconnue, mais la dernière lecture date de moins d'une minute
    assert await cache.lookup(["switch.a", "light.new"]) == (A, True)
    assert fetch.calls == 1
    clock.t += 30
    await cache.lookup(["switch.a", "light.new"])
    assert fetch.calls == 2
    # toujours inconnue (Home Assistant ne la donne pas encore) : pas avant une minute
    clock.t += 59
    await cache.lookup(["switch.a", "light.new"])
    assert fetch.calls == 2
    clock.t += 1
    assert await cache.lookup(["switch.a", "light.new"]) == (B, True)
    assert fetch.calls == 3


async def test_cache_known_entities_do_not_trigger_reread():
    fetch, clock = FakeFetch(A, B), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 120
    await cache.lookup(["switch.a", "sun.sun"])
    assert fetch.calls == 1


@pytest.mark.parametrize("error", [HaUnreachable("refusé", 401), HaUnreachable("refusé", 403),
                                   HaUnreachable("délai"), RuntimeError("imprévu")])
async def test_cache_failure_without_data_gives_unknown(error):
    cache = DeviceCache(FakeFetch(error), now=Clock())
    assert await cache.lookup(["switch.a"]) == ({}, False)


async def test_cache_failure_keeps_last_known_result():
    fetch, clock = FakeFetch(A, HaUnreachable("refusé", 403)), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 600
    assert await cache.lookup(["switch.a"]) == (A, True)
    assert fetch.calls == 2


async def test_cache_failures_are_retried_at_most_once_a_minute():
    fetch, clock = FakeFetch(HaUnreachable("refusé", 403)), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 59
    await cache.lookup(["switch.a"])
    assert fetch.calls == 1
    clock.t += 1
    await cache.lookup(["switch.a"])
    assert fetch.calls == 2


async def test_cache_after_stale_failure_retries_once_a_minute_not_each_call():
    fetch, clock = FakeFetch(A, HaUnreachable("délai"), HaUnreachable("délai"), B), Clock()
    cache = DeviceCache(fetch, now=clock)
    await cache.lookup(["switch.a"])
    clock.t += 600
    await cache.lookup(["switch.a"])  # échec, garde A
    clock.t += 10
    await cache.lookup(["switch.a"])
    assert fetch.calls == 2
    clock.t += 50
    await cache.lookup(["switch.a"])  # échec
    clock.t += 60
    assert await cache.lookup(["switch.a"]) == (B, True)
    assert fetch.calls == 4


async def test_cache_logs_never_contain_token_nor_address(caplog):
    def handler(request):
        return httpx.Response(401, text="401: Unauthorized")

    # httpx (qui écrit l'URL) est ramené à WARNING par main.setup_logging, testé dans test_cycle.py.
    caplog.set_level(logging.DEBUG, logger="reseau_agent")
    async with _client(handler) as http:
        ha = HomeAssistantClient(HA_URL, HA_TOKEN, http)
        cache = DeviceCache(ha.fetch_devices, now=Clock())
        assert await cache.lookup(["switch.a"]) == ({}, False)
    ours = [r for r in caplog.records if r.name.startswith("reseau_agent")]
    text = "\n".join(r.getMessage() + " " + str(r.exc_info or "") for r in ours)
    assert ours, "l'échec doit être journalisé"
    assert HA_TOKEN not in text and "ha-prive" not in text


# --- VAO-12-2 : délai en paramètre et journal précis ----------------------------------------------


def _ok_handler(seen):
    def handler(request: httpx.Request) -> httpx.Response:
        seen.append(request)
        return httpx.Response(200, text=json.dumps([["switch.a", "d", None, "Prise"]]))
    return handler


async def test_fetch_devices_default_timeout_is_five_seconds():
    seen = []
    async with _client(_ok_handler(seen)) as http:
        await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices()
    assert DEVICES_TIMEOUT_SECONDS == 5.0
    assert seen[0].extensions["timeout"]["read"] == 5.0


async def test_fetch_devices_sends_the_requested_timeout():
    seen = []
    async with _client(_ok_handler(seen)) as http:
        await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices(timeout=20.0)
    assert DEVICES_BACKGROUND_TIMEOUT_SECONDS == 20.0
    assert seen[0].extensions["timeout"]["read"] == 20.0


@pytest.mark.parametrize("error, kind", [
    (httpx.ReadTimeout("slow"), "timeout"),
    (httpx.ConnectTimeout("slow"), "timeout"),
    (httpx.ConnectError("refused"), "unreachable"),
])
async def test_fetch_devices_error_kind_on_transport_error(error, kind):
    def handler(request):
        raise error

    async with _client(handler) as http:
        with pytest.raises(HaUnreachable) as info:
            await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices(timeout=20.0)
    assert info.value.kind == kind
    assert info.value.status_code is None


async def test_fetch_devices_error_kind_on_unreadable_answer_and_http():
    async with _client(lambda r: httpx.Response(200, text="TemplateError: boom")) as http:
        with pytest.raises(HaUnreachable) as info:
            await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices()
    assert info.value.kind == "unreadable"
    async with _client(lambda r: httpx.Response(403, text="Forbidden")) as http:
        with pytest.raises(HaUnreachable) as info:
            await HomeAssistantClient(HA_URL, HA_TOKEN, http).fetch_devices()
    assert info.value.kind == "http" and info.value.status_code == 403


def _cache_log(caplog) -> str:
    ours = [r for r in caplog.records if r.name.startswith("reseau_agent")]
    assert ours, "l'échec doit être journalisé"
    return "\n".join(r.getMessage() + " " + str(r.exc_info or "") for r in ours)


@pytest.mark.parametrize("handler, expected, absent", [
    (lambda r: (_ for _ in ()).throw(httpx.ReadTimeout("slow")), "délai dépassé (20 s)", "injoignable"),
    (lambda r: (_ for _ in ()).throw(httpx.ConnectError("refused")), "injoignable", "délai"),
    (lambda r: httpx.Response(200, text="TemplateError: boom"), "réponse illisible", "injoignable"),
    (lambda r: httpx.Response(403, text="Forbidden"), "HTTP 403", "injoignable"),
])
async def test_cache_log_tells_timeout_from_unreachable(caplog, handler, expected, absent):
    caplog.set_level(logging.DEBUG, logger="reseau_agent")
    async with _client(handler) as http:
        ha = HomeAssistantClient(HA_URL, HA_TOKEN, http)
        cache = DeviceCache(functools.partial(ha.fetch_devices, timeout=20.0), now=Clock())
        assert await cache.lookup(["switch.a"]) == ({}, False)
    text = _cache_log(caplog)
    assert expected in text and absent not in text
    assert HA_TOKEN not in text and "ha-prive" not in text


# --- VAO-12-3 : lecture en tâche de fond, attente bornée, préchargement ----------------------------


class SlowFetch:
    """Fausse lecture qui ne finit que quand on ouvre la porte."""

    def __init__(self, result):
        self.result = result
        self.gate = asyncio.Event()
        self.calls = 0
        self.cancelled = False

    async def __call__(self):
        self.calls += 1
        try:
            await self.gate.wait()
        except asyncio.CancelledError:
            self.cancelled = True
            raise
        return dict(self.result)


class FakeSleep:
    def __init__(self, clock):
        self.clock = clock
        self.calls = []

    async def __call__(self, seconds):
        self.calls.append(seconds)
        self.clock.t += seconds


async def _settle():
    for _ in range(5):
        await asyncio.sleep(0)


def test_lookup_wait_is_five_seconds_by_default():
    assert LOOKUP_WAIT_SECONDS == 5.0
    assert DeviceCache(FakeFetch(A))._wait == 5.0


async def test_preload_then_first_lookup_needs_no_new_read():
    fetch, clock = FakeFetch(A), Clock()
    cache = DeviceCache(fetch, now=clock, sleep=FakeSleep(clock))
    await cache.preload()
    assert fetch.calls == 1
    assert await cache.lookup(["switch.a", "sun.sun"]) == (A, True)
    assert fetch.calls == 1


async def test_lookup_during_preload_waits_for_it_without_second_read():
    fetch, clock = SlowFetch(A), Clock()
    cache = DeviceCache(fetch, now=clock, wait=1.0)
    preload = asyncio.create_task(cache.preload())
    await _settle()
    assert fetch.calls == 1
    asyncio.get_running_loop().call_later(0.01, fetch.gate.set)
    assert await cache.lookup(["switch.a"]) == (A, True)
    await preload
    assert fetch.calls == 1


async def test_slow_read_lookup_answers_after_bounded_wait_and_read_goes_on():
    fetch, clock = SlowFetch(A), Clock()
    cache = DeviceCache(fetch, now=clock, wait=0.05)
    started = time.monotonic()
    assert await cache.lookup(["switch.a"]) == ({}, False)
    assert time.monotonic() - started < 1.0
    clock.t += 120  # même au-delà d'une minute, une lecture en cours n'en lance pas une deuxième
    assert await cache.lookup(["switch.a"]) == ({}, False)
    assert fetch.calls == 1 and not fetch.cancelled
    fetch.gate.set()
    await _settle()
    assert await cache.lookup(["switch.a"]) == (A, True)
    assert fetch.calls == 1


async def test_slow_reread_keeps_last_result_while_waiting():
    fetch, clock = FakeFetch(A), Clock()
    cache = DeviceCache(fetch, now=clock, wait=0.05)
    await cache.lookup(["switch.a"])
    slow = SlowFetch(B)
    cache._fetch = slow
    clock.t += 600
    assert await cache.lookup(["switch.a"]) == (A, True)
    slow.gate.set()
    await _settle()
    assert await cache.lookup(["switch.a"]) == (B, True)


@pytest.mark.parametrize("error", [HaUnreachable("délai", kind="timeout", timeout=20.0), RuntimeError("imprévu")])
async def test_preload_failure_retries_once_after_a_minute(error):
    fetch, clock = FakeFetch(error), Clock()
    sleep = FakeSleep(clock)
    cache = DeviceCache(fetch, now=clock, sleep=sleep)
    await cache.preload()  # jamais d'exception
    assert sleep.calls == [60.0]
    assert fetch.calls == 2
    assert await cache.lookup(["switch.a"]) == ({}, False)
    assert fetch.calls == 2  # moins d'une minute après le nouvel essai


async def test_preload_failure_then_success_on_the_retry():
    fetch, clock = FakeFetch(HaUnreachable("délai", kind="timeout", timeout=20.0), A), Clock()
    cache = DeviceCache(fetch, now=clock, sleep=FakeSleep(clock))
    await cache.preload()
    assert fetch.calls == 2
    assert await cache.lookup(["switch.a"]) == (A, True)
    assert fetch.calls == 2


async def test_preload_success_does_not_retry():
    fetch, clock = FakeFetch(A), Clock()
    sleep = FakeSleep(clock)
    await DeviceCache(fetch, now=clock, sleep=sleep).preload()
    assert sleep.calls == [] and fetch.calls == 1


async def test_aclose_cancels_the_read_in_progress():
    fetch = SlowFetch(A)
    cache = DeviceCache(fetch, now=Clock(), wait=0.01)
    await cache.lookup(["switch.a"])
    await cache.aclose()
    assert fetch.cancelled
    await cache.aclose()  # sans lecture en cours : rien à faire


# --- VAO-12-5 : modèle Jinja allégé (chaque ligne écrite directement) -----------------------------


def test_template_writes_each_row_without_copying_a_list():
    assert "namespace" not in DEVICES_TEMPLATE and "ns.rows" not in DEVICES_TEMPLATE
    assert DEVICES_TEMPLATE.startswith("[") and DEVICES_TEMPLATE.endswith("]")
    assert "| to_json }}" in DEVICES_TEMPLATE
    assert "',' if not loop.last else ''" in DEVICES_TEMPLATE
    assert "device_attr(d, 'name_by_user') if d else none" in DEVICES_TEMPLATE
    assert "device_attr(d, 'name') if d else none" in DEVICES_TEMPLATE


def test_parse_devices_reads_rows_written_one_by_one():
    rows = [["switch.prise", "dev2", "Prise du bureau", "P110"], ["sun.sun", None, None, None],
            ["light.salon", "dev3", None, "Lampe \"salon\" é"]]
    # forme rendue par le nouveau modèle : « [ » + chaque ligne en JSON séparée par « , » + « ] »
    text = "[" + ",".join(json.dumps(r, ensure_ascii=False) for r in rows) + "]"
    assert parse_devices(text) == parse_devices(json.dumps(rows)) == {
        "switch.prise": ("dev2", "Prise du bureau"),
        "sun.sun": (None, None),
        "light.salon": ("dev3", "Lampe \"salon\" é"),
    }
    assert parse_devices("[]") == {}
