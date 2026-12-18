"""VAO-92 : événements destinés à l'app (endpoint /app-events), détection entité indisponible durable.

Stockage en kv (JSON borné) : réglages synchronisés depuis l'app (seuil + opt-in par entité),
événements en attente (acquittés par l'app), suivi des indisponibilités en cours.
Aucun événement de retour en ligne n'est généré ici pour l'app.
"""
from __future__ import annotations

import json
from datetime import datetime, timedelta, timezone

from reseau_agent.store import Store
from reseau_agent.timeutil import from_iso, to_iso

_SETTINGS_KEY = "app_events_settings"
_EVENTS_KEY = "app_events_pending"
_TRACK_KEY = "app_entities_down"
_MAX_EVENTS = 100
ALLOWED_THRESHOLDS = (5, 15, 60)
DEFAULT_THRESHOLD = 15


def _loads(raw, default):
    if not raw:
        return default
    try:
        return json.loads(raw)
    except Exception:
        return default


class AppEventStore:
    def __init__(self, store_or_path):
        self._store = Store(store_or_path) if isinstance(store_or_path, str) else store_or_path

    # -- réglages -------------------------------------------------------------
    def settings(self) -> dict:
        d = _loads(self._store.get_kv(_SETTINGS_KEY), {})
        threshold = d.get("threshold_minutes", DEFAULT_THRESHOLD)
        if threshold not in ALLOWED_THRESHOLDS:
            threshold = DEFAULT_THRESHOLD
        return {"threshold_minutes": threshold,
                "entity_ids": sorted(str(x) for x in d.get("entity_ids", []) if isinstance(x, str))}

    def set_settings(self, threshold_minutes: int, entity_ids: list[str]) -> dict:
        if threshold_minutes not in ALLOWED_THRESHOLDS:
            raise ValueError("threshold_minutes invalide")
        self._store.set_kv(_SETTINGS_KEY, json.dumps({
            "threshold_minutes": threshold_minutes,
            "entity_ids": sorted({x for x in entity_ids if isinstance(x, str)}),
        }))
        return self.settings()

    # -- événements ------------------------------------------------------------
    def _events(self) -> list[dict]:
        return _loads(self._store.get_kv(_EVENTS_KEY), [])

    def _save_events(self, events: list[dict]) -> None:
        self._store.set_kv(_EVENTS_KEY, json.dumps(events[-_MAX_EVENTS:]))

    def append(self, event: dict) -> dict:
        events = self._events()
        nxt = max((int(e.get("id", 0)) for e in events), default=0) + 1
        ev = {"id": nxt, "kind": event["kind"], "title": event["title"], "body": event.get("body", ""),
              "entity_id": event.get("entity_id"), "mac": event.get("mac"),
              "created_at": event.get("created_at") or to_iso(datetime.now(timezone.utc))}
        events.append(ev)
        self._save_events(events)
        return ev

    def pending(self) -> list[dict]:
        return self._events()

    def ack(self, ids: list[int]) -> None:
        drop = set(ids)
        self._save_events([e for e in self._events() if e.get("id") not in drop])

    # -- suivi indisponibilités (état interne du tracker) ----------------------
    def track_state(self) -> dict:
        return _loads(self._store.get_kv(_TRACK_KEY), {})

    def save_track_state(self, state: dict) -> None:
        self._store.set_kv(_TRACK_KEY, json.dumps(state))


class EntityDownTracker:
    """Émet un événement par entité opt-in indisponible depuis >= seuil, une seule fois par coupure."""

    def __init__(self, store: AppEventStore):
        self._store = store

    def update(self, now: datetime, unavailable: dict[str, datetime | None]) -> list[dict]:
        """[entity_id] -> début connu de l'indisponibilité (None = inconnu, suivi dès la 1re vue)."""
        settings = self._store.settings()
        threshold = timedelta(minutes=settings["threshold_minutes"])
        opted = set(settings["entity_ids"])
        state = self._store.track_state()  # id -> {"since": iso, "alerted": bool}
        emitted = []
        for entity_id in list(state):
            if entity_id not in unavailable:
                del state[entity_id]  # revenue : prochaine coupure durable = nouvel événement
        for entity_id, since in unavailable.items():
            entry = state.get(entity_id)
            if entry is None:
                start = since if since is not None else now
                entry = {"since": to_iso(start), "alerted": False}
                state[entity_id] = entry
            elif since is not None:
                known = from_iso(entry["since"])
                if since < known:
                    entry["since"] = to_iso(since)
            if entry.get("alerted") or entity_id not in opted:
                continue
            start = from_iso(entry["since"]) if isinstance(entry.get("since"), str) else since or now
            if now - start >= threshold:
                entry["alerted"] = True
                emitted.append(self._store.append({
                    "kind": "entity", "title": entity_id,
                    "body": f"Indisponible depuis {int((now - start).total_seconds() // 60)} min",
                    "entity_id": entity_id, "mac": None, "created_at": to_iso(now)}))
        self._store.save_track_state(state)
        return emitted
