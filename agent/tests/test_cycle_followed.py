"""VAO-76 : le cycle ne suit que l'union des sélections (et purge les entités disparues de HA)."""
from datetime import datetime, timezone

from reseau_agent.alerts import AlertTracker
from reseau_agent.main import Deps, run_cycle
from reseau_agent.models import CheckResult
from reseau_agent.store import Store

T0 = datetime(2026, 1, 1, 12, 0, tzinfo=timezone.utc)


class FakeHa:
    def __init__(self, states, up=True):
        self.states = list(states)
        self.up = up
        self.last_states = None

    async def check(self, now):
        if not self.up:
            self.last_states = None
            return CheckResult("home_assistant", False, "injoignable", {}, now)
        self.last_states = [dict(s) for s in self.states]
        return CheckResult("home_assistant", True, None, {"entities": len(self.states)}, now)


class FakeFreebox:
    async def check(self, now):
        return CheckResult("freebox", True, None, {}, now)


class FakeNotifier:
    async def send(self, title, message):
        return True


class FakeDeviceDetails:
    def __init__(self, rows=None):
        self.rows = dict(rows or {})

    async def lookup_details(self, entity_ids):
        return dict(self.rows), True

    def snapshot(self):
        return dict(self.rows), True


def make_deps(states, device_rows=None, up=True, exclude=None):
    store = Store(":memory:")
    deps = Deps(store, FakeHa(states, up), FakeFreebox(), AlertTracker(store), FakeNotifier(), [],
                entity_exclude=list(exclude or []))
    deps.device_details = FakeDeviceDetails(device_rows)
    return deps


def entity_ids(store):
    return {r[0] for r in store.conn.execute("SELECT entity_id FROM entities")}


async def test_unfollowed_entities_are_not_recorded():
    deps = make_deps([{"entity_id": "light.a", "state": "on"}, {"entity_id": "light.b", "state": "off"}])
    deps.store.set_followed("dev-1", ["light.a"])
    await run_cycle(deps, T0)
    assert entity_ids(deps.store) == {"light.a"}


async def test_no_selection_keeps_the_legacy_tracking():
    # Union vide (aucune sélection) : comportement historique, tout est enregistré (tests existants immuables).
    deps = make_deps([{"entity_id": "light.a", "state": "on"}])
    await run_cycle(deps, T0)
    assert entity_ids(deps.store) == {"light.a"}


async def test_entity_gone_from_ha_is_pruned():
    deps = make_deps([{"entity_id": "light.a", "state": "on"}])
    deps.store.set_followed("dev-1", ["light.gone"])
    await run_cycle(deps, T0)
    assert deps.store.followed("dev-1") == []


async def test_ha_unreachable_keeps_the_selection():
    deps = make_deps([{"entity_id": "light.a", "state": "on"}], up=False)
    deps.store.set_followed("dev-1", ["light.gone"])
    await run_cycle(deps, T0)
    assert deps.store.followed("dev-1") == ["light.gone"]


async def test_empty_ha_list_does_not_prune_the_selection():
    # Revue finale (Minor 1) : une réponse HA vide ne doit jamais vider les sélections.
    deps = make_deps([])
    deps.store.set_followed("dev-1", ["light.gone"])
    await run_cycle(deps, T0)
    assert deps.store.followed("dev-1") == ["light.gone"]


async def test_cleared_selection_stops_the_tracking():
    # Revue finale (registre 1) : une sélection existe mais est vide -> plus rien n'est enregistré.
    deps = make_deps([{"entity_id": "light.a", "state": "on"}])
    deps.store.set_followed("dev-1", [])
    await run_cycle(deps, T0)
    assert entity_ids(deps.store) == set()


async def test_config_excluded_entity_is_not_pruned():
    deps = make_deps([{"entity_id": "light.a", "state": "on"}], exclude=["light.a"])
    deps.store.set_followed("dev-1", ["light.a"])
    await run_cycle(deps, T0)
    assert deps.store.followed("dev-1") == ["light.a"]


async def test_device_components_keep_only_followed_devices():
    states = [{"entity_id": "cover.a", "state": "open"}, {"entity_id": "cover.b", "state": "open"}]
    rows = {"cover.a": ("dev1", "Portail", "X"), "cover.b": ("dev2", "Garage", "X")}
    deps = make_deps(states, rows)
    deps.store.set_followed("dev-1", ["cover.a"])
    await run_cycle(deps, T0)
    components = set(deps.store.latest())
    assert "ha:dev1" in components
    assert "ha:dev2" not in components


async def test_meross_component_kept_only_when_its_entity_is_followed():
    states = [{"entity_id": "switch.m1", "state": "on"}, {"entity_id": "switch.other", "state": "off"}]
    rows = {"switch.m1": ("mdev", "Prise M", "Meross")}
    deps = make_deps(states, rows)  # aucune sélection : comportement historique, composant gardé
    await run_cycle(deps, T0)
    assert any(c.startswith("meross:") for c in deps.store.latest())
    deps2 = make_deps(states, rows)
    deps2.store.set_followed("dev-1", ["switch.m1"])
    await run_cycle(deps2, T0)
    assert any(c.startswith("meross:") for c in deps2.store.latest())
    deps3 = make_deps(states, rows)  # une sélection existe, mais pas cette entité
    deps3.store.set_followed("dev-1", ["switch.other"])
    await run_cycle(deps3, T0)
    assert not any(c.startswith("meross:") for c in deps3.store.latest())
