import base64
from datetime import datetime, timedelta, timezone

import httpx

from reseau_agent.alerts import Alert, AlertTracker
from reseau_agent.notify import NtfyNotifier
from reseau_agent.store import Store

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def at(m):
    return T0 + timedelta(minutes=m)


def make(tmp_path):
    return AlertTracker(Store(str(tmp_path / "t.db")))


def fail_until_down(tracker):
    for m in range(60):
        assert tracker.update(at(m), ha_ok=False) is None
    return tracker.update(at(60), ha_ok=False)


def test_one_down_alert_at_60_minutes_then_silence_after_confirm(tmp_path):
    tracker = make(tmp_path)
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(60))
    alert = tracker.update(at(60), ha_ok=False)
    assert alert == Alert("down", since=T0)
    tracker.confirm_sent(alert)
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(61, 120))


def test_unconfirmed_alert_is_returned_again_next_cycle(tmp_path):
    tracker = make(tmp_path)
    alert = fail_until_down(tracker)
    assert tracker.update(at(61), ha_ok=False) == alert
    assert tracker.update(at(62), ha_ok=False) == alert
    tracker.confirm_sent(alert)
    assert tracker.update(at(63), ha_ok=False) is None


def test_down_needs_three_failures_even_after_delay(tmp_path):
    tracker = AlertTracker(Store(str(tmp_path / "t.db")), gap_reset=timedelta(hours=3))
    assert tracker.update(at(0), ha_ok=False) is None
    assert tracker.update(at(90), ha_ok=False) is None  # 2 échecs seulement
    assert tracker.update(at(91), ha_ok=False) == Alert("down", since=T0)


def test_recovered_alert_only_after_a_confirmed_down_alert(tmp_path):
    tracker = make(tmp_path)
    alert = fail_until_down(tracker)
    tracker.confirm_sent(alert)
    rec = tracker.update(at(70), ha_ok=True)
    assert rec == Alert("recovered", since=T0)
    assert tracker.update(at(71), ha_ok=True) == rec  # re-renvoyé tant que non confirmé
    tracker.confirm_sent(rec)
    assert tracker.update(at(72), ha_ok=True) is None
    # état remis à zéro : nouvelle panne repart de son premier échec
    assert tracker.update(at(80), ha_ok=False) is None
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(81, 140))
    assert tracker.update(at(140), ha_ok=False) == Alert("down", since=at(80))


def test_recovery_with_unconfirmed_down_is_silent_and_resets(tmp_path):
    tracker = make(tmp_path)
    assert fail_until_down(tracker) is not None
    assert tracker.update(at(61), ha_ok=True) is None
    assert tracker.update(at(62), ha_ok=False) is None
    assert tracker.update(at(63), ha_ok=False) is None


def test_failure_while_recovered_unconfirmed_continues_outage_silently(tmp_path):
    tracker = make(tmp_path)
    tracker.confirm_sent(fail_until_down(tracker))
    assert tracker.update(at(70), ha_ok=True) == Alert("recovered", since=T0)
    assert tracker.update(at(71), ha_ok=False) is None
    assert tracker.update(at(200), ha_ok=False) is None  # pas de nouveau down
    assert tracker.update(at(201), ha_ok=True) == Alert("recovered", since=T0)


def test_short_outage_resets_and_never_alerts(tmp_path):
    tracker = make(tmp_path)
    for m in range(30):
        assert tracker.update(at(m), ha_ok=False) is None
    assert tracker.update(at(30), ha_ok=True) is None
    for m in range(70, 130):
        assert tracker.update(at(m), ha_ok=False) is None
    assert tracker.update(at(130), ha_ok=False) == Alert("down", since=at(70))


def test_state_survives_restart(tmp_path):
    tracker = make(tmp_path)
    for m in range(30):
        tracker.update(at(m), ha_ok=False)
    tracker = make(tmp_path)  # redémarrage en pleine panne (< gap_reset)
    for m in range(30, 60):
        assert tracker.update(at(m), ha_ok=False) is None
    assert tracker.update(at(60), ha_ok=False) == Alert("down", since=T0)


def test_restart_with_pending_down_returns_it_again(tmp_path):
    tracker = make(tmp_path)
    alert = fail_until_down(tracker)
    tracker = make(tmp_path)
    assert tracker.update(at(61), ha_ok=False) == alert


def test_restart_after_confirmed_down_sends_no_second_down(tmp_path):
    tracker = make(tmp_path)
    tracker.confirm_sent(fail_until_down(tracker))
    tracker = make(tmp_path)
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(61, 100))
    assert tracker.update(at(100), ha_ok=True) == Alert("recovered", since=T0)


def test_gap_discards_stale_series_and_restarts_timer(tmp_path):
    tracker = make(tmp_path)
    tracker.update(at(0), ha_ok=False)
    tracker.update(at(1), ha_ok=False)  # fails=2, puis arrêt de l'agent
    tracker = make(tmp_path)
    assert tracker.update(at(300), ha_ok=False) is None  # nouvelle série
    assert tracker.update(at(301), ha_ok=False) is None
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(302, 360))
    assert tracker.update(at(360), ha_ok=False) == Alert("down", since=at(300))


def test_gap_discards_pending_unconfirmed_down(tmp_path):
    tracker = make(tmp_path)
    assert fail_until_down(tracker) is not None
    assert tracker.update(at(200), ha_ok=False) is None  # longue interruption


def test_gap_after_confirmed_down_keeps_outage(tmp_path):
    tracker = make(tmp_path)
    tracker.confirm_sent(fail_until_down(tracker))
    assert tracker.update(at(300), ha_ok=False) is None
    assert tracker.update(at(301), ha_ok=False) is None
    assert tracker.update(at(500), ha_ok=True) == Alert("recovered", since=T0)


def test_gap_below_threshold_keeps_timer(tmp_path):
    tracker = make(tmp_path)
    for m in range(30):
        tracker.update(at(m), ha_ok=False)
    assert tracker.update(at(39), ha_ok=False) is None  # trou de 10 min = seuil
    assert all(tracker.update(at(m), ha_ok=False) is None for m in range(40, 60))
    assert tracker.update(at(60), ha_ok=False) == Alert("down", since=T0)


def test_legacy_state_without_last_check_loads(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    store.set_kv("alert_state", '{"fails": 2, "first_failure": "2026-12-10T08:00:00+00:00",'
                 ' "down_confirmed": false, "pending": null}')
    tracker = AlertTracker(store)
    assert tracker.update(at(1), ha_ok=False) is None


def make_notifier(handler):
    client = httpx.AsyncClient(transport=httpx.MockTransport(handler))
    return NtfyNotifier("https://ntfy.example/", "topic", client)


async def test_ntfy_send_posts_text_with_title():
    seen = {}

    def handler(request):
        seen["url"] = str(request.url)
        seen["title"] = request.headers["Title"]
        seen["body"] = request.content
        return httpx.Response(200)

    assert await make_notifier(handler).send("Home Assistant injoignable", "Panne") is True
    assert seen == {"url": "https://ntfy.example/topic",
                    "title": "Home Assistant injoignable", "body": b"Panne"}


async def test_ntfy_accented_title_is_rfc2047_encoded():
    seen = {}

    def handler(request):
        seen["title"] = request.headers["Title"]
        return httpx.Response(200)

    assert await make_notifier(handler).send("Réseau rétabli", "ok") is True
    b64 = seen["title"].removeprefix("=?UTF-8?B?").removesuffix("?=")
    assert base64.b64decode(b64).decode() == "Réseau rétabli"


async def test_ntfy_send_returns_false_on_non_2xx():
    assert await make_notifier(lambda r: httpx.Response(500)).send("t", "m") is False


async def test_ntfy_send_returns_false_on_network_error():
    def handler(request):
        raise httpx.ConnectError("boom")

    assert await make_notifier(handler).send("t", "m") is False
