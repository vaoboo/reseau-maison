"""VAO-55 (V3.7) : état de l'agent (table agent_status, schéma v5) enregistré
correctement et exposé dans /status pour l'affichage sur l'écran Accueil."""
from datetime import datetime, timedelta, timezone

from fastapi.testclient import TestClient

from reseau_agent.api import create_app
from reseau_agent.models import CheckResult
from reseau_agent.store import Store

TOKEN = "secret-token"
AUTH = {"Authorization": f"Bearer {TOKEN}"}
T0 = datetime(2026, 12, 11, 9, 0, tzinfo=timezone.utc)


def test_fresh_database_has_an_agent_status_row(tmp_path):
    store = Store(str(tmp_path / "fresh.db"))
    row = store.get_agent_status()
    assert row is not None
    assert row["status"] == "offline"
    assert row["last_success"] == 0


def test_record_ok_sets_last_success_and_seen(tmp_path):
    store = Store(str(tmp_path / "agent.db"))
    store.record_agent_status(T0, "ok", 0)
    row = store.get_agent_status()
    assert row["status"] == "ok"
    assert row["last_success"] == int(T0.timestamp())
    assert row["last_seen_at"] == int(T0.timestamp())
    assert row["error_count"] == 0


def test_record_error_keeps_last_success(tmp_path):
    store = Store(str(tmp_path / "agent.db"))
    store.record_agent_status(T0, "ok", 0)
    later = T0 + timedelta(minutes=5)
    store.record_agent_status(later, "error", 2)
    row = store.get_agent_status()
    assert row["status"] == "error"
    assert row["last_success"] == int(T0.timestamp())  # unchanged
    assert row["last_seen_at"] == int(later.timestamp())
    assert row["error_count"] == 2


def test_record_offline_keeps_last_success(tmp_path):
    store = Store(str(tmp_path / "agent.db"))
    store.record_agent_status(T0, "ok", 0)
    store.record_agent_status(T0 + timedelta(minutes=1), "offline", 3)
    row = store.get_agent_status()
    assert row["status"] == "offline"
    assert row["last_success"] == int(T0.timestamp())


def _client(get_agent_status=None):
    async def get_states():
        return []

    latest = {"agent": CheckResult("agent", True, None, {}, T0)}
    app = create_app(TOKEN, lambda: latest, get_states, get_agent_status=get_agent_status)
    return TestClient(app)


def test_status_exposes_agent_status_fields():
    row = {
        "status": "ok", "last_success": int(T0.timestamp()),
        "last_seen_at": int(T0.timestamp()), "error_count": 0,
    }
    body = _client(lambda: row).get("/status", headers=AUTH).json()
    agent = next(c for c in body["components"] if c["id"] == "agent")
    assert agent["agent_status"] == "ok"
    assert agent["agent_last_success"] == int(T0.timestamp())
    assert agent["agent_last_seen"] == int(T0.timestamp())


def test_status_without_agent_status_provider_keeps_old_shape():
    # Older wiring (no provider): the app fields stay absent, it falls back gracefully.
    body = _client().get("/status", headers=AUTH).json()
    agent = next(c for c in body["components"] if c["id"] == "agent")
    assert "agent_status" not in agent
