from datetime import datetime, timedelta, timezone

from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.store import Store

T0 = datetime(2026, 12, 17, 10, 0, tzinfo=timezone.utc)
M1 = "00:53:00:00:00:01"


def _device(ip="192.0.2.42", at=T0):
    return NetworkDevice(M1, "Cam", None, "wifi", True, at, ip)


def _store(tmp_path, seen=True):
    """Magasin avec (par défaut) l'appareil M1 déjà vu : un profil n'existe que pour un appareil connu."""
    store = Store(str(tmp_path / "s.db"))
    if seen:
        store.record_network(T0, NetworkSnapshot([_device()], T0, True, None))
    return store


def test_ip_is_stored_and_kept_when_a_poll_has_none(tmp_path):
    store = _store(tmp_path)
    store.record_network(T0 + timedelta(minutes=5), NetworkSnapshot([_device(ip=None)], T0, True, None))
    assert store.network_ips() == {M1: "192.0.2.42"}  # dernière valeur connue


def test_ip_survives_a_restart(tmp_path):
    _store(tmp_path)
    assert _store(tmp_path).network_ips() == {M1: "192.0.2.42"}


def test_profile_round_trip_and_partial_update(tmp_path):
    store = _store(tmp_path)
    assert store.network_profile(M1) == {}
    assert store.set_network_profile(M1, {"custom_name": "Caméra Jardin", "room": "salle_jeux"}, T0) == {
        "custom_name": "Caméra Jardin", "icon": None, "room": "salle_jeux", "custom_link": None}
    assert store.set_network_profile(M1, {"icon": "camera"}, T0)["custom_name"] == "Caméra Jardin"
    assert store.network_profiles()[M1]["room"] == "salle_jeux"  # clé inconnue de l'app conservée telle quelle


def test_profile_for_an_unknown_mac_is_refused(tmp_path):
    store = _store(tmp_path, seen=False)
    assert store.set_network_profile(M1, {"room": "salon"}, T0) is None
    assert store.network_profile(M1) == {}


def test_profile_none_clears_a_field(tmp_path):
    store = _store(tmp_path)
    store.set_network_profile(M1, {"custom_name": "X", "custom_link": "wired"}, T0)
    assert store.set_network_profile(M1, {"custom_name": None, "custom_link": None}, T0) == {
        "custom_name": None, "icon": None, "room": None, "custom_link": None}
    assert store.network_profile(M1)["custom_name"] is None


def test_profile_unreadable_json_is_ignored(tmp_path):
    store = _store(tmp_path)
    store.set_kv("net_profile:" + M1, "{pas du json")
    assert store.network_profile(M1) == {}
    assert store.network_profiles() == {}


def test_purge_deletes_ip_and_profile(tmp_path):
    store = _store(tmp_path)
    store.set_network_profile(M1, {"room": "salon"}, T0)
    store.purge_network_devices(T0 + timedelta(days=66))
    assert store.network_ips() == {} and store.network_profiles() == {}


def test_purge_loop_deletes_ip_and_profile(tmp_path):
    store = _store(tmp_path)
    store.set_network_profile(M1, {"room": "salon"}, T0)
    store.purge(T0 + timedelta(days=66))
    assert store.network_ips() == {} and store.network_profiles() == {}
