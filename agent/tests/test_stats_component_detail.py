"""VAO-90 : détail d'un composant réseau (présence, coupures, jours) via GET /stats/components/{id}."""
from fastapi.testclient import TestClient

from conftest import seeded_store
from reseau_agent.api import create_app
from reseau_agent.stats import StatsService

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}
MAC = "00:53:00:00:00:01"
CODE = f"net:{MAC}"


class FakeStats:
    def __init__(self, detail=None):
        self.detail = detail

    def component(self, component, days):
        return self.detail


def make_client(stats=None):
    async def get_states():
        return []

    app = create_app(TOKEN, lambda: {}, get_states, stats=stats)
    return TestClient(app)


def test_component_detail_lists_outages_and_days(tmp_path):
    store, now = seeded_store(tmp_path, ("2026-12-09T00:00:00Z", "2026-12-11T00:00:00Z"))
    with store.conn:  # la FK component_outages → components impose de créer le composant d'abord
        store.conn.execute("INSERT INTO components (code, label) VALUES (?, 'Cam')", (CODE,))
        store.conn.execute(
            "INSERT INTO component_outages (component, started_at, ended_at, end_reason) "
            "VALUES (?, ?, ?, 'recovered')", (CODE, "2026-12-09T10:00:00Z", "2026-12-09T12:00:00Z"))
    service = StatsService(store, "Europe/Paris", 65, now=lambda: now)
    d = service.component(CODE, 30)
    assert d["id"] == CODE and d["label"] == "Cam"
    assert d["outages"] == [{"started_at": "2026-12-09T10:00:00+00:00",
                             "ended_at": "2026-12-09T12:00:00+00:00", "end_reason": "recovered"}]
    assert d["daily"] and d["availability_pct"] is not None
    assert d["observed_pct"] > 0


def test_component_detail_unknown_is_404():
    client = make_client(FakeStats(None))
    r = client.get(f"/stats/components/{CODE}", headers=AUTH)
    assert r.status_code == 404
    assert r.json() == {"error": "component_not_found"}


def test_component_detail_requires_the_token():
    client = make_client(FakeStats(None))
    assert client.get(f"/stats/components/{CODE}").status_code == 401


def test_component_detail_without_stats_is_503():
    client = make_client()
    r = client.get(f"/stats/components/{CODE}", headers=AUTH)
    assert r.status_code == 503
    assert r.json() == {"error": "stats_unavailable"}
