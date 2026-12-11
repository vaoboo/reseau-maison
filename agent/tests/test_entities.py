from reseau_agent.entities import normalize_entity, parse_states


def raw(entity_id, state="on", **attrs):
    return {"entity_id": entity_id, "state": state, "attributes": attrs}


def test_parse_states_applies_exclusion_patterns():
    states = [raw("light.salon"), raw("device_tracker.phone"), raw("sensor.temp")]
    result = parse_states(states, ["device_tracker.*"])
    assert [e.entity_id for e in result] == ["light.salon", "sensor.temp"]


def test_parse_states_exclusion_is_case_sensitive():
    result = parse_states([raw("Light.Salon")], ["light.*"])
    assert [e.entity_id for e in result] == ["Light.Salon"]


def test_parse_states_extracts_domain_name_and_state():
    [e] = parse_states([raw("light.salon", "unavailable", friendly_name="Salon")], [])
    assert (e.entity_id, e.domain, e.friendly_name, e.state) == ("light.salon", "light", "Salon", "unavailable")


def test_parse_states_tolerates_malformed_items_and_deduplicates_keeping_last():
    items = [
        "oops", {"state": "on"}, {"entity_id": 3},
        {"entity_id": "a.b", "state": None, "attributes": "x"},
        raw("a.b", "off", friendly_name=5),
        raw("a.b", "on", friendly_name="B"),
    ]
    [e] = parse_states(items, [])
    assert (e.entity_id, e.state, e.friendly_name) == ("a.b", "on", "B")
    [e] = parse_states(items[:4], [])
    assert (e.state, e.friendly_name) == ("unknown", None)


def test_normalize_entity_keeps_api_shape():
    n = normalize_entity({"entity_id": "sensor.t", "state": "3", "last_changed": "x",
                          "attributes": {"unit_of_measurement": "C"}})
    assert n["unit"] == "C" and n["domain"] == "sensor" and n["last_changed"] == "x"


def test_parse_states_keeps_last_changed():
    # V3.2-21 (G9): the start of an outage seen at start-up.
    raw = [{"entity_id": "light.a", "state": "unavailable", "last_changed": "2026-12-11T05:41:00.123+00:00"},
           {"entity_id": "light.b", "state": "on"}]
    got = {e.entity_id: e.last_changed for e in parse_states(raw, [])}
    assert got == {"light.a": "2026-12-11T05:41:00.123+00:00", "light.b": None}
