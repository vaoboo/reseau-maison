import asyncio
import json
from datetime import datetime, timezone

from reseau_agent.collectors.home_assistant import (
    DEVICES_TEMPLATE, HomeAssistantClient, match_network_devices, parse_device_rows,
)
from reseau_agent.devices import DeviceCache
from reseau_agent.models import NetworkDevice

NOW = datetime(2026, 12, 14, 22, 40, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"
M2 = "00:53:00:00:00:02"


def _device(mac, name):
    return NetworkDevice(mac, name, "Documentation", "wifi", True, NOW)


def test_template_exposes_device_connections():
    assert "connections" in DEVICES_TEMPLATE
    # VAO-6 : connections est un set côté Home Assistant, le to_json du
    # rendu échoue ("Type is not JSON serializable: set", HTTP 400) sans |list.
    assert "(device_attr(d, 'connections') | list) if d else none" in DEVICES_TEMPLATE


def test_parse_device_rows_keeps_normalized_macs():
    text = json.dumps([
        ["media_player.sonos", "dev1", "Sonos Cuisine", None, "Sonos",
         [["mac", M1.lower()], ["zigbee", "abcd"]]],
        ["switch.prise", "dev2", None, "Prise", None, []],
    ])
    rows = parse_device_rows(text)
    assert rows["media_player.sonos"][3] == (M1,)
    assert rows["switch.prise"][3] == ()
    assert rows["media_player.sonos"][1] == "Sonos Cuisine"


def test_match_by_mac_wins_over_a_different_name():
    rows = {
        "media_player.sonos": ("dev1", "Sonos Cuisine", "Sonos", (M1,)),
    }
    assert match_network_devices(rows, [_device(M1, "Autre nom")]) == {M1: "dev1"}


def test_match_by_normalized_name_when_no_mac_is_known():
    rows = {
        "media_player.sonos": ("dev1", "Sonos Cuisine", "Sonos", ()),
    }
    assert match_network_devices(rows, [_device(M2, "Sonos-Cuisine")]) == {M2: "dev1"}


def test_no_link_when_neither_mac_nor_name_matches():
    rows = {"media_player.sonos": ("dev1", "Sonos Cuisine", "Sonos", (M1,))}
    assert match_network_devices(rows, [_device(M2, "Inconnu")]) == {}


def test_match_ignores_rows_without_device_id():
    rows = {"sun.sun": (None, "Soleil", None, (M1,))}
    assert match_network_devices(rows, [_device(M1, "Soleil")]) == {}


async def test_lookup_details_keeps_macs_but_lookup_keeps_vao11_contract():
    async def fetch():
        return {"media_player.sonos": ("dev1", "Sonos", "Sonos", (M1,))}

    cache = DeviceCache(fetch)
    rows, known = await cache.lookup_details(["media_player.sonos"])
    assert known is True
    assert rows["media_player.sonos"][3] == (M1,)

    legacy, known = await cache.lookup(["media_player.sonos"])
    assert known is True
    assert legacy == {"media_player.sonos": ("dev1", "Sonos")}


async def test_fetch_device_details_posts_the_connections_template():
    seen = []

    def handler(request):
        seen.append(json.loads(request.content))
        return httpx.Response(200, text=json.dumps([
            ["media_player.sonos", "dev1", None, "Sonos", None, [["mac", M1]]],
        ]), headers={"content-type": "text/plain"})

    import httpx
    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as http:
        client = HomeAssistantClient("http://ha.example", "tok", http)
        rows = await client.fetch_device_details()
    assert seen == [{"template": DEVICES_TEMPLATE}]
    assert rows["media_player.sonos"][3] == (M1,)
