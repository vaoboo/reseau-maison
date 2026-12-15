from datetime import datetime, timezone

import pytest

from reseau_agent.device_components import DeviceOutageTracker, derive_ha_device_components

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def test_primary_entity_follows_domain_priority():
    states = [
        {"entity_id": "sensor.sonos_temp", "state": "unavailable"},  # excluded domain
        {"entity_id": "media_player.sonos", "state": "on"},
        {"entity_id": "camera.sonos", "state": "on"},  # lower priority domain
    ]
    devices = {s["entity_id"]: ("dev1", "Sonos Salon", "Sonos") for s in states}
    comps = derive_ha_device_components(states, devices, T0)
    assert len(comps) == 1
    assert comps[0].component == "ha:dev1"
    assert comps[0].ok is True
    assert comps[0].label == "Sonos Salon"
    assert comps[0].metrics["primary"] == "media_player.sonos"


@pytest.mark.parametrize("domain", ["device_tracker", "sensor", "binary_sensor", "switch", "light"])
def test_excluded_domains_do_not_create_a_component(domain):
    states = [{"entity_id": f"{domain}.thing", "state": "on"}]
    devices = {f"{domain}.thing": ("dev1", "Chose", "X")}
    assert derive_ha_device_components(states, devices, T0) == []


def test_sonos_losing_an_excluded_sensor_stays_online():
    states = [
        {"entity_id": "media_player.sonos", "state": "on"},
        {"entity_id": "sensor.sonos_temp", "state": "unavailable"},
    ]
    devices = {s["entity_id"]: ("dev1", "Sonos Salon", "Sonos") for s in states}
    comps = derive_ha_device_components(states, devices, T0)
    assert comps[0].ok is True
    assert comps[0].metrics == {"entities": 1, "unavailable": 0, "primary": "media_player.sonos"}


def test_fallback_when_primary_unavailable_but_another_entity_responds():
    states = [
        {"entity_id": "media_player.cam", "state": "unavailable"},  # prioritaire
        {"entity_id": "camera.cam", "state": "off"},
    ]
    devices = {s["entity_id"]: ("dev1", "Caméra", "X") for s in states}
    comps = derive_ha_device_components(states, devices, T0)
    assert comps[0].ok is True
    assert comps[0].metrics["primary"] == "media_player.cam"


def test_all_tracked_entities_unavailable_marks_the_device_down():
    states = [
        {"entity_id": "camera.cam", "state": "unavailable"},
        {"entity_id": "media_player.cam", "state": "unavailable"},
    ]
    devices = {s["entity_id"]: ("dev1", "Caméra", "X") for s in states}
    comps = derive_ha_device_components(states, devices, T0)
    assert comps[0].ok is False
    assert comps[0].detail == "2/2 indisponible"


def test_unknown_counts_as_unavailable_and_off_not_home_as_online():
    states = [
        {"entity_id": "camera.unknown", "state": "unknown"},
        {"entity_id": "media_player.tv", "state": "off"},
        {"entity_id": "vacuum.robot", "state": "not_home"},
    ]
    devices = {s["entity_id"]: (s["entity_id"], "Appareil", "X") for s in states}
    comps = {c.component: c for c in derive_ha_device_components(states, devices, T0)}
    assert comps["ha:camera.unknown"].ok is False
    assert comps["ha:media_player.tv"].ok is True
    assert comps["ha:vacuum.robot"].ok is True


def test_device_without_tracked_entity_is_absent():
    states = [{"entity_id": "switch.plug", "state": "on"}]
    devices = {"switch.plug": ("dev1", "Prise", "X")}
    assert derive_ha_device_components(states, devices, T0) == []


def test_two_consecutive_unavailable_cycles_are_required():
    tracker = DeviceOutageTracker()
    assert tracker.update("ha:dev1", True) is True
    assert tracker.update("ha:dev1", False) is True   # premier cycle : encore en ligne
    assert tracker.update("ha:dev1", False) is False  # second cycle : coupure
    assert tracker.update("ha:dev1", False) is False
    assert tracker.update("ha:dev1", True) is True    # retour immédiat
    assert tracker.update("ha:dev1", False) is True   # la série a été remise à zéro


def test_forget_missing_resets_removed_devices():
    tracker = DeviceOutageTracker()
    tracker.update("ha:dev1", False)
    tracker.update("ha:dev1", False)
    tracker.forget_missing({"ha:dev2"})
    assert tracker.update("ha:dev1", False) is True
