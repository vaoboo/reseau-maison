import pytest

from reseau_agent.collectors.mac import (
    is_locally_administered, normalize_mac, normalize_name, vendor_prefix,
)


@pytest.mark.parametrize("value", [
    "aa:bb:cc:dd:ee:ff",
    "AA-BB-CC-DD-EE-FF",
    "aabb.ccdd.eeff",
    "  AA:BB:CC:DD:EE:FF  ",
])
def test_normalize_mac_accepts_common_writings(value):
    assert normalize_mac(value) == "AA:BB:CC:DD:EE:FF"


@pytest.mark.parametrize("value", [None, "", "junk", "AA:BB:CC", "AA:BB:CC:DD:EE:GG", 42])
def test_normalize_mac_rejects_invalid_values(value):
    assert normalize_mac(value) is None


def test_locally_administered_bit():
    assert is_locally_administered("02:00:00:00:00:01") is True
    assert is_locally_administered("00:53:00:00:00:01") is False
    assert is_locally_administered(None) is False


def test_vendor_prefix_uses_a_small_embedded_table():
    assert vendor_prefix("00:53:00:00:00:01") == "Documentation"
    assert vendor_prefix("02:00:00:00:00:01") is None


@pytest.mark.parametrize("value, expected", [
    ("  Sonos  Cuisine ", "sonos cuisine"),
    ("Café-éclair", "cafe eclair"),
    ("Ordinateur_du_Bureau", "ordinateur du bureau"),
])
def test_normalize_name(value, expected):
    assert normalize_name(value) == expected
