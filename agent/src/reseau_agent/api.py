import secrets
from datetime import datetime, timezone
from typing import Awaitable, Callable

from fastapi import Depends, FastAPI, Header
from fastapi.responses import JSONResponse

from reseau_agent.collectors.home_assistant import HaUnreachable
from reseau_agent.models import CheckResult

LABELS = {
    "freebox": "Freebox",
    "home_assistant": "Home Assistant",
    "tapo": "Wifi Tapo",
    "agent": "Agent (PC)",
}


def normalize_entity(raw: dict) -> dict:
    entity_id = raw["entity_id"]
    attributes = raw.get("attributes")
    if not isinstance(attributes, dict):
        attributes = {}
    state = raw.get("state")
    last_changed = raw.get("last_changed")
    friendly_name = attributes.get("friendly_name")
    unit = attributes.get("unit_of_measurement")
    return {
        "entity_id": entity_id,
        "domain": entity_id.split(".", 1)[0],
        "state": state if isinstance(state, str) else "unknown",
        "friendly_name": friendly_name if isinstance(friendly_name, str) else None,
        "unit": unit if isinstance(unit, str) else None,
        "last_changed": last_changed if isinstance(last_changed, str) else "",
        "attributes": attributes,
    }


class _Unauthorized(Exception):
    pass


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def create_app(
    token: str,
    get_latest: Callable[[], dict[str, CheckResult]],
    get_states: Callable[[], Awaitable[list[dict]]],
) -> FastAPI:
    app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)
    expected = f"Bearer {token}".encode()

    def require_token(authorization: str | None = Header(default=None)) -> None:
        given = (authorization or "").encode()
        if not secrets.compare_digest(given, expected):
            raise _Unauthorized()

    @app.exception_handler(_Unauthorized)
    async def _unauthorized(request, exc):
        return JSONResponse({"error": "unauthorized"}, status_code=401)

    @app.get("/status", dependencies=[Depends(require_token)])
    async def status() -> dict:
        latest = get_latest()
        components = [
            {
                "id": cid,
                "label": LABELS[cid],
                "ok": latest[cid].ok,
                "detail": latest[cid].detail,
                "metrics": latest[cid].metrics,
                "checked_at": latest[cid].checked_at.isoformat(),
            }
            for cid in LABELS
            if cid in latest
        ]
        return {"generated_at": _now_iso(), "components": components}

    @app.get("/entities", dependencies=[Depends(require_token)])
    async def entities():
        try:
            states = await get_states()
        except HaUnreachable:
            return JSONResponse({"error": "home_assistant_unreachable"}, status_code=503)
        entities = [
            normalize_entity(s)
            for s in states
            if isinstance(s, dict) and isinstance(s.get("entity_id"), str)
        ]
        return {"generated_at": _now_iso(), "entities": entities}

    return app
