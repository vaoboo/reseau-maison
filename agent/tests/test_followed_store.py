"""VAO-76 : sélection de suivi par appareil Android (clé kv par appareil)."""
from datetime import datetime, timezone

from reseau_agent.store import Store

NOW = datetime(2026, 12, 17, 10, 0, tzinfo=timezone.utc)


def test_followed_is_empty_by_default_and_sorted(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    assert store.followed("dev-1") == []
    assert store.set_followed("dev-1", ["light.b", "light.a"]) == ["light.a", "light.b"]
    assert store.followed("dev-1") == ["light.a", "light.b"]


def test_set_followed_replaces_only_that_device(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a"])
    store.set_followed("dev-2", ["switch.b"])
    store.set_followed("dev-1", ["sensor.c"])
    assert store.followed("dev-1") == ["sensor.c"]
    assert store.followed("dev-2") == ["switch.b"]


def test_set_followed_accepts_an_empty_selection(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a"])
    assert store.set_followed("dev-1", []) == []
    assert store.followed("dev-1") == []


def test_followed_union_merges_devices_without_duplicates(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a", "light.b"])
    store.set_followed("dev-2", ["light.b", "switch.c"])
    assert store.followed_union() == {"light.a", "light.b", "switch.c"}


def test_prune_followed_removes_entities_gone_from_home_assistant(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a", "light.gone"])
    store.set_followed("dev-2", ["light.gone"])
    assert store.prune_followed({"light.a"}) == 2
    assert store.followed("dev-1") == ["light.a"]
    assert store.followed("dev-2") == []


def test_followed_survives_a_reopen_and_bad_values_are_ignored(tmp_path):
    path = str(tmp_path / "a.db")
    Store(path).set_followed("dev-1", ["light.a", "light.b"])
    store = Store(path)  # réouverture de la base
    assert store.followed("dev-1") == ["light.a", "light.b"]
    store.set_kv("followed:dev-2", "pas du json")
    assert store.followed("dev-2") == []
    assert store.followed_union() == {"light.a", "light.b"}
