from datetime import datetime, timezone

import httpx

from reseau_agent.collectors.freebox import FreeboxCollector, speed_from_result
from reseau_agent.models import CheckResult, SpeedSample

NOW = datetime(2026, 12, 10, 12, 0, 0, tzinfo=timezone.utc)


def _collector_client(connection_result: dict) -> httpx.AsyncClient:
    def handler(request: httpx.Request) -> httpx.Response:
        path = request.url.path
        if path == "/api_version":
            return httpx.Response(200, json={"api_base_url": "/api/", "api_version": "8.0"})
        if path == "/api/v8/login/" and request.method == "GET":
            return httpx.Response(200, json={"success": True, "result": {"challenge": "c"}})
        if path == "/api/v8/login/session/":
            return httpx.Response(
                200, json={"success": True, "result": {"session_token": "s"}}
            )
        if path == "/api/v8/connection/":
            return httpx.Response(200, json={"success": True, "result": connection_result})
        return httpx.Response(404)

    return httpx.AsyncClient(transport=httpx.MockTransport(handler))


async def test_check_includes_line_speeds_converted_to_mbps():
    conn = {
        "rate_down": 125000,
        "rate_up": 12500,
        "bandwidth_down": 940_000_000,
        "bandwidth_up": 500_000_000,
    }
    async with _collector_client(conn) as http:
        r = await FreeboxCollector("h", "app", "tok", http).check(NOW)
    assert r.ok is True
    assert r.metrics["line_down_mbps"] == 940.0
    assert r.metrics["line_up_mbps"] == 500.0
    assert r.metrics["down_mbps"] == 1.0


async def test_check_without_line_fields_omits_them():
    async with _collector_client({"rate_down": 125000, "rate_up": 12500}) as http:
        r = await FreeboxCollector("h", "app", "tok", http).check(NOW)
    assert r.ok is True
    assert r.metrics == {"down_mbps": 1.0, "up_mbps": 0.1}


async def test_check_with_non_numeric_line_fields_omits_them():
    conn = {"rate_down": 125000, "rate_up": 12500, "bandwidth_down": "x", "bandwidth_up": None}
    async with _collector_client(conn) as http:
        r = await FreeboxCollector("h", "app", "tok", http).check(NOW)
    assert r.ok is True
    assert "line_down_mbps" not in r.metrics and "line_up_mbps" not in r.metrics


def test_speed_from_result_maps_rate_and_line():
    res = CheckResult(
        "freebox",
        True,
        None,
        {"down_mbps": 1.5, "up_mbps": 0.5, "line_down_mbps": 940.0, "line_up_mbps": 500.0},
        NOW,
    )
    assert speed_from_result(res) == SpeedSample(NOW, 1.5, 0.5, 940.0, 500.0)


def test_speed_from_result_without_line_gives_none_line():
    res = CheckResult("freebox", True, None, {"down_mbps": 1.5, "up_mbps": 0.5}, NOW)
    assert speed_from_result(res) == SpeedSample(NOW, 1.5, 0.5, None, None)


def test_speed_from_result_is_none_when_box_is_down():
    assert speed_from_result(CheckResult("freebox", False, "injoignable", {}, NOW)) is None
