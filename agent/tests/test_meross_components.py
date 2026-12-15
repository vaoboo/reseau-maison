from datetime import datetime, timezone

from reseau_agent.device_components import derive_meross_components

T0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


def test_meross_component_from_device_entities():
    # two entities same device, one unavailable
    states = [
        {"entity_id": "switch.plug_a", "state": "on", "attributes": {"friendly_name": "Prise A"}},
        {"entity_id": "sensor.plug_a_power", "state": "unavailable", "attributes": {"friendly_name": "Puissance A"}},
    ]
    devices = {
        "switch.plug_a": ("dev1", "Prise bureau", "Meross"),
        "sensor.plug_a_power": ("dev1", "Prise bureau", "Meross"),
    }
    comps = derive_meross_components(states, devices, T0)
    assert len(comps) == 1
    c = comps[0]
    assert c.component == "meross:sensor.plug_a_power"  # first entity_id alphabetically
    assert c.ok is False
    assert c.metrics == {"entities": 2, "unavailable": 1}
    assert c.detail == "1/2 indisponible"


def test_meross_available_component():
    states = [
        {"entity_id": "switch.plug_b", "state": "off", "attributes": {"friendly_name": "Prise B"}},
    ]
    devices = {"switch.plug_b": ("dev2", "Prise salon", "meross")}  # case-insensitive
    comps = derive_meross_components(states, devices, T0)
    assert len(comps) == 1
    c = comps[0]
    assert c.component == "meross:switch.plug_b"
    assert c.ok is True
    assert c.detail is None


def test_meross_ignores_non_meross_and_no_device():
    states = [
        {"entity_id": "switch.other", "state": "on", "attributes": {}},
        {"entity_id": "light.no_device", "state": "on", "attributes": {}},
    ]
    devices = {
        "switch.other": ("dev3", "Autre", "Tapo"),
        "light.no_device": (None, None, None),
    }
    assert derive_meross_components(states, devices, T0) == []


def test_meross_component_stable_key_is_first_entity():
    states = [
        {"entity_id": "sensor.z_power", "state": "on", "attributes": {}},
        {"entity_id": "switch.a_plug", "state": "on", "attributes": {}},
    ]
    devices = {
        "sensor.z_power": ("dev1", "Prise", "Meross"),
        "switch.a_plug": ("dev1", "Prise", "Meross"),
    }
    comps = derive_meross_components(states, devices, T0)
    assert comps[0].component == "meross:sensor.z_power"  # sorted by entity_id
