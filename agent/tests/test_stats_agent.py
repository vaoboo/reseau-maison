"""VAO-56 (V3.7) : les statistiques de l'agent sur le PC sont publiées comme les
autres composants d'infrastructure, pour la rangée « Agent sur le PC » de l'écran
Statistiques (disponibilité jour par jour, période 7/30/60 jours)."""
from conftest import seeded_store

from reseau_agent.stats import StatsService
from reseau_agent.store import Store
from reseau_agent.timeutil import from_iso

A, B = "2026-12-09T00:00:00Z", "2026-12-11T00:00:00Z"


def _service(store, now=B):
    return StatsService(store, "Europe/Paris", 65, lambda: from_iso(now))


def test_components_include_agent_after_the_three_infra_components(tmp_path):
    store, _ = seeded_store(tmp_path, (A, B))
    body = _service(store).components(days=60)
    ids = [c["id"] for c in body["components"]]
    assert ids[:4] == ["freebox", "home_assistant", "tapo", "agent"]
    agent = body["components"][3]
    assert agent["label"]
    # Observed during the whole seeded period and never in outage: 100 %.
    assert agent["availability_pct"] == 100.0
    assert agent["outage_count"] == 0
    assert agent["total_downtime_s"] == 0
    assert agent["daily"]


def test_agent_component_is_present_without_any_measurement(tmp_path):
    # No observation at all: the app shows "—"/sans mesure instead of crashing.
    body = _service(Store(str(tmp_path / "empty.db"))).components(days=7)
    agent = next(c for c in body["components"] if c["id"] == "agent")
    assert agent["availability_pct"] is None
    assert agent["outage_count"] == 0
