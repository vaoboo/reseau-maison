import copy

import pytest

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


# VAO-48 : aucun jeton dans /entities. Toutes les valeurs ci-dessous sont inventées.


def filtered(**attrs):
    return normalize_entity(raw("camera.entree", **attrs))["attributes"]


@pytest.mark.parametrize("name", [
    "access_token", "Token", "TOKENS", "password", "wifi_Password", "client_secret", "SECRET",
    "api_key", "Camera_API_KEY",
])
def test_normalize_entity_drops_attributes_with_a_secret_name(name):
    assert filtered(**{name: "faux-jeton", "brightness": 12}) == {"brightness": 12}


def test_normalize_entity_drops_secret_names_whatever_the_value_type():
    assert filtered(access_tokens=["faux-1", "faux-2"], password=None, secret={"a": 1}, api_key=42) == {}


@pytest.mark.parametrize("value", [
    "/api/camera_proxy/camera.entree?token=faux-jeton",
    "/media/local/a.jpg?authSig=faux-signature",
    "https://exemple.invalid/x?a=1&ACCESS_TOKEN=faux",
    "/media/local/a.jpg?authsig=faux",
    "rtsp://utilisateur:motdepasse@192.0.2.1:554/flux",
    "http://admin:mdp#1?x@camera.invalid/flux",
    "Flux : HTTPS://u:p@camera.invalid",
    "rtsp://:motdepasse@camera.invalid/flux",
])
def test_normalize_entity_drops_text_values_holding_a_secret(value):
    assert filtered(entity_picture=value, icon="mdi:camera") == {"icon": "mdi:camera"}


@pytest.mark.parametrize("value", [
    "https://exemple.invalid:8123/a?b=c",
    "http://utilisateur@exemple.invalid/a",
    "https://exemple.invalid/a?contact=moi@exemple.invalid",
    "contact : moi@exemple.invalid",
    "Token du salon",
    "Mot de passe oublié",
])
def test_normalize_entity_keeps_ordinary_text_values(value):
    assert filtered(attribution=value) == {"attribution": value}


def test_normalize_entity_filters_nested_lists_and_dicts():
    assert filtered(
        streams=["https://exemple.invalid/a", "rtsp://u:p@camera.invalid", ["b?token=faux", "c"]],
        options={"Token": "faux", "nom": "Entrée", "urls": [{"url": "d?authSig=faux", "id": 1}],
                 "vide": ["e?token=faux"]},
    ) == {
        "streams": ["https://exemple.invalid/a", ["c"]],
        "options": {"nom": "Entrée", "urls": [{"id": 1}], "vide": []},
    }


def test_normalize_entity_keeps_name_unit_and_other_attributes():
    attrs = {"friendly_name": "Caméra entrée", "unit_of_measurement": "°C", "brightness": 0, "restored": False,
             "device_class": None, "hs_color": [1.5, 2], "access_token": "faux"}
    n = normalize_entity(raw("camera.entree", **attrs))
    assert (n["friendly_name"], n["unit"]) == ("Caméra entrée", "°C")
    assert n["attributes"] == {k: v for k, v in attrs.items() if k != "access_token"}


def test_normalize_entity_does_not_change_the_raw_item():
    item = raw("camera.entree", access_token="faux", streams=["a?token=faux", {"password": "faux", "id": 1}])
    before = copy.deepcopy(item)
    normalize_entity(item)
    assert item == before
