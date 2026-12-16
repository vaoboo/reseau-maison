"""VAO-23 : le résumé de /stats/box horodate le pic instantané du trafic descendant."""
from conftest import seeded_store

from reseau_agent.stats import StatsService
from reseau_agent.timeutil import from_iso

A, B = "2026-12-09T00:00:00Z", "2026-12-11T00:00:00Z"


def _service(store, now=B):
    return StatsService(store, "Europe/Paris", 65, lambda: from_iso(now))


def test_max_at_is_the_sample_of_the_downstream_peak(tmp_path):
    store, _ = seeded_store(
        tmp_path, (A, B),
        speeds=[("2026-12-10T10:00:00Z", 10.0, 1.0, 100.0, 50.0),
                ("2026-12-10T11:00:00Z", 42.0, 2.0, 100.0, 50.0),
                ("2026-12-10T12:00:00Z", 20.0, 3.0, 100.0, 50.0)])
    summary = _service(store).box(days=60)["speeds"]["summary"]
    assert summary["rate_down_mbps"]["max"] == 42.0
    assert summary["max_at"] == "2026-12-10T11:00:00Z"


def test_max_at_is_none_without_measure(tmp_path):
    store, _ = seeded_store(tmp_path, (A, B))
    summary = _service(store).box(days=60)["speeds"]["summary"]
    assert summary["max_at"] is None
