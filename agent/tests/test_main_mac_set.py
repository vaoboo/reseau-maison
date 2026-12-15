"""Contrôle de _save_mac_set / _load_mac_set (json doit être importé dans main.py)."""
from reseau_agent.main import _load_mac_set, _save_mac_set
from reseau_agent.store import Store


def test_mac_set_roundtrip():
    store = Store(":memory:")
    values = {"aa:bb:cc", "dd:ee:ff"}
    _save_mac_set(store, "network_seen_macs", values)
    raw = store.get_kv("network_seen_macs")
    assert raw is not None
    assert _load_mac_set(store, "network_seen_macs") == values


def test_mac_set_empty_roundtrip():
    store = Store(":memory:")
    _save_mac_set(store, "network_seen_macs", set())
    assert _load_mac_set(store, "network_seen_macs") == set()
