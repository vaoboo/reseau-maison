import logging
import re
import secrets
from datetime import datetime, timezone
from typing import Annotated, Awaitable, Callable

from fastapi import Depends, FastAPI, Header, Query
from fastapi.responses import JSONResponse
from pydantic import BaseModel

from reseau_agent.app_events import AppEventStore
from reseau_agent.collectors.home_assistant import HaUnreachable
from reseau_agent.collectors.mac import normalize_mac
from reseau_agent.entities import normalize_entity
from reseau_agent.models import CheckResult
from reseau_agent.network import clean_network_profile
from reseau_agent.stats import StatsService

log = logging.getLogger("reseau_agent.api")

# VAO-11 : get_devices(entity_ids) -> ({entity_id: (device_id, device_name)}, devices_known)
GetDevices = Callable[[list[str]], Awaitable[tuple[dict[str, tuple[str | None, str | None]], bool]]]
GetNetwork = Callable[[], dict]
# VAO-55 (V3.7) : ligne agent_status relue pour /status (epoch secondes), None chez un agent plus ancien.
GetAgentStatus = Callable[[], dict | None]
# VAO-76 : sélection de suivi par appareil Android (lue / remplacée).
FollowedGet = Callable[[str], list[str]]
FollowedSet = Callable[[str, list[str]], list[str]]
# VAO-90 : personnalisation réseau (nom, icône, pièce, type) ; None = MAC inconnue.
SetNetworkProfile = Callable[[str, dict], dict | None]
# L'identifiant d'appareil vient de l'app : UUID local, jamais partagé. Borné pour rester une clé kv sûre.
_DEVICE_ID = re.compile(r"^[A-Za-z0-9_-]{1,64}$")


class FollowedBody(BaseModel):
    entity_ids: list[str] = []


class AppSettingsBody(BaseModel):
    threshold_minutes: int = 15
    entity_ids: list[str] = []


class AppAckBody(BaseModel):
    ids: list[int] = []


class NetworkProfileBody(BaseModel):
    custom_name: str | None = None
    icon: str | None = None
    room: str | None = None
    custom_link: str | None = None

LABELS = {
    "freebox": "Freebox",
    "home_assistant": "Home Assistant",
    "tapo": "Wifi Tapo",
    "agent": "Agent (PC)",
}


class _Unauthorized(Exception):
    pass


def _now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _component(cid: str, r: CheckResult) -> dict:
    # `metrics` stays an object of numbers: the Tapo offline list goes apart, always present for Tapo.
    metrics = {k: v for k, v in r.metrics.items() if k != "offline_ids"}
    out = {
        "id": cid,
        "label": LABELS.get(cid, r.label or cid),
        "ok": r.ok,
        "detail": r.detail,
        "metrics": metrics,
        "checked_at": r.checked_at.isoformat(),
    }
    if cid == "tapo":
        out["offline"] = list(r.metrics.get("offline_ids", []))
    return out


def create_app(
    token: str,
    get_latest: Callable[[], dict[str, CheckResult]],
    get_states: Callable[[], Awaitable[list[dict]]],
    stats: StatsService | None = None,
    keep_days: int = 65,
    get_devices: GetDevices | None = None,
    get_network: GetNetwork | None = None,
    get_agent_status: GetAgentStatus | None = None,
    followed_get: FollowedGet | None = None,
    followed_set: FollowedSet | None = None,
    set_network_profile: SetNetworkProfile | None = None,
    app_events: AppEventStore | None = None,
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
        # V3.6: static order is preserved for the app; dynamic components follow, sorted and labelled.
        ids = [cid for cid in LABELS if cid in latest]
        ids += sorted(cid for cid in latest if cid not in LABELS)
        components = [_component(cid, latest[cid]) for cid in ids]
        # VAO-55 (V3.7) : état dédié de l'agent sur son composant, seulement quand il est lu.
        if get_agent_status is not None:
            try:
                agent_row = get_agent_status()
            except Exception:
                log.warning("état de l'agent illisible pour /status", exc_info=True)
                agent_row = None
            if agent_row:
                for comp in components:
                    if comp["id"] == "agent":
                        comp["agent_status"] = agent_row["status"]
                        comp["agent_last_success"] = agent_row["last_success"]
                        comp["agent_last_seen"] = agent_row["last_seen_at"]
                        break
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
        devices, known = {}, False
        if get_devices is not None:
            try:  # jamais de 503 pour les appareils : sans eux, l'application groupe par type
                devices, known = await get_devices([e["entity_id"] for e in entities])
            except Exception as exc:
                log.warning("appareils Home Assistant indisponibles (%s)", type(exc).__name__)
                devices, known = {}, False
        for e in entities:
            e["device_id"], e["device_name"] = devices.get(e["entity_id"], (None, None))
        return {"generated_at": _now_iso(), "entities": entities, "devices_known": known}

    # Async routes on purpose: they run on the event loop thread like the collector, which shares the
    # SQLite connection with them, so the queries never interleave with a record_cycle transaction.
    Days = Annotated[int, Query(ge=1)]

    def _unavailable() -> JSONResponse:
        return JSONResponse({"error": "stats_unavailable"}, status_code=503)

    @app.get("/stats/components", dependencies=[Depends(require_token)])
    async def stats_components(days: Days = 60):
        return stats.components(days) if stats else _unavailable()

    @app.get("/stats/components/{component}", dependencies=[Depends(require_token)])
    async def stats_component(component: str, days: Days = 60):
        if stats is None:
            return _unavailable()
        result = stats.component(component, days)
        if result is None:
            return JSONResponse({"error": "component_not_found"}, status_code=404)
        return result

    @app.get("/stats/box", dependencies=[Depends(require_token)])
    async def stats_box(days: Days = 60):
        return stats.box(days) if stats else _unavailable()

    @app.get("/stats/entities", dependencies=[Depends(require_token)])
    async def stats_entities(
        days: Days = 60,
        limit: Annotated[int, Query(ge=1, le=1000)] = 500,
        offset: Annotated[int, Query(ge=0)] = 0,
    ):
        return stats.entities(days, limit, offset) if stats else _unavailable()

    @app.get("/stats/entities/{entity_id}", dependencies=[Depends(require_token)])
    async def stats_entity(entity_id: str, days: Days = 60):
        if stats is None:
            return _unavailable()
        result = stats.entity(entity_id, days)
        if result is None:
            return JSONResponse({"error": "entity_not_found"}, status_code=404)
        return result

    @app.get("/network", dependencies=[Depends(require_token)])
    async def network() -> dict:
        if get_network is None:
            return {"available": False, "error": "indisponible", "polled_at": None,
                    "counts": {"total": 0, "wired": 0, "wifi": 0, "new": 0, "unknown": 0, "silent": 0}, "devices": []}
        return get_network()

    @app.put("/network/devices/{mac}", dependencies=[Depends(require_token)])
    async def network_device_profile(mac: str, body: NetworkProfileBody):
        """VAO-90 : écrit la personnalisation d'un appareil connu, jamais hostname/vendor/link."""
        normalized = normalize_mac(mac)
        if normalized is None:
            return JSONResponse({"error": "invalid_mac"}, status_code=400)
        if set_network_profile is None:
            return JSONResponse({"error": "unavailable"}, status_code=503)
        try:
            fields = clean_network_profile(body.model_dump(exclude_unset=True))
        except ValueError:
            return JSONResponse({"error": "invalid_profile"}, status_code=400)
        saved = set_network_profile(normalized, fields)
        if saved is None:
            return JSONResponse({"error": "device_not_found"}, status_code=404)
        return {"mac": normalized, **saved}

    def _device(x_device_id: str | None) -> str | JSONResponse:
        """VAO-76 : identifiant d'appareil obligatoire, borné à l'alphabet des clés kv."""
        if not x_device_id or not x_device_id.strip():
            return JSONResponse({"error": "device_id_required"}, status_code=400)
        dev = x_device_id.strip()
        if not _DEVICE_ID.match(dev):
            return JSONResponse({"error": "invalid_device_id"}, status_code=400)
        return dev

    @app.get("/followed", dependencies=[Depends(require_token)])
    async def followed_read(x_device_id: str | None = Header(default=None)):
        dev = _device(x_device_id)
        if isinstance(dev, JSONResponse):
            return dev
        return {"device_id": dev, "entity_ids": followed_get(dev) if followed_get else []}

    @app.put("/followed", dependencies=[Depends(require_token)])
    async def followed_write(body: FollowedBody, x_device_id: str | None = Header(default=None)):
        dev = _device(x_device_id)
        if isinstance(dev, JSONResponse):
            return dev
        return {"device_id": dev, "entity_ids": followed_set(dev, body.entity_ids) if followed_set else []}

    # VAO-92 : canal applicatif (nouvel endpoint, pas d'abonnement ntfy direct côté app).
    @app.get("/app-events", dependencies=[Depends(require_token)])
    async def app_events_read():
        if app_events is None:
            return {"events": [], "settings": {"threshold_minutes": 15, "entity_ids": []}}
        return {"events": app_events.pending(), "settings": app_events.settings()}

    @app.put("/app-events/settings", dependencies=[Depends(require_token)])
    async def app_events_settings(body: AppSettingsBody):
        if app_events is None:
            return JSONResponse({"error": "unavailable"}, status_code=503)
        try:
            return app_events.set_settings(body.threshold_minutes, body.entity_ids)
        except ValueError:
            return JSONResponse({"error": "invalid_threshold"}, status_code=400)

    @app.post("/app-events/ack", dependencies=[Depends(require_token)])
    async def app_events_ack(body: AppAckBody):
        if app_events is not None:
            app_events.ack(body.ids)
        return {"acked": body.ids}

    return app
