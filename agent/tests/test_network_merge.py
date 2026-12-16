from datetime import datetime, timedelta, timezone

from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.network import merge_snapshots

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M = "00:53:00:00:00:01"
LATER = NOW + timedelta(minutes=1)

def _dev(mac=M, name=None, link="wired", online=True, vendor=None, at=NOW):
    return NetworkDevice(mac, name, vendor, link, online, at)

def _snap(devices, ok=True, error=None):
    return NetworkSnapshot(devices, NOW, ok, error)

def test_merge_keeps_one_row_per_mac_and_takes_the_first_name():
    merged = merge_snapshots([_snap([_dev(name="Salon Deco", link="wifi")]),
                              _snap([_dev(name="salon-freebox")])], NOW)
    assert len(merged.devices) == 1
    assert merged.devices[0].hostname == "Salon Deco"

def test_merge_prefers_wifi_whatever_the_order():
    merged = merge_snapshots([_snap([_dev(link="wired")]), _snap([_dev(link="wifi")])], NOW)
    assert merged.devices[0].link == "wifi"

def test_merge_keeps_online_if_any_source_sees_it():
    merged = merge_snapshots([_snap([_dev(online=False)]), _snap([_dev(online=True)])], NOW)
    assert merged.devices[0].online is True

def test_merge_keeps_the_most_recent_sighting():
    merged = merge_snapshots([_snap([_dev(at=NOW)]), _snap([_dev(at=LATER)])], NOW)
    assert merged.devices[0].seen_at == LATER

def test_merge_is_ok_if_one_source_answered():
    merged = merge_snapshots([_snap([], ok=False, error="Deco injoignable"), _snap([])], NOW)
    assert merged.ok is True and merged.error is None

def test_merge_joins_errors_when_all_sources_fail():
    merged = merge_snapshots([_snap([], ok=False, error="box injoignable"),
                              _snap([], ok=False, error="Deco injoignable")], NOW)
    assert merged.ok is False
    assert merged.error == "box injoignable · Deco injoignable"

def test_merge_without_source_is_a_clean_state():
    merged = merge_snapshots([], NOW)
    assert (merged.ok, merged.devices, merged.error) == (False, [], "aucune source réseau")
