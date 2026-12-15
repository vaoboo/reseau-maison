"""Derive per-device components from Home Assistant states + device registry info (V3.6)."""
from __future__ import annotations

from datetime import datetime

from reseau_agent.models import CheckResult

# VAO-52: domains to track as HA device components (order = primary-entity priority).
TRACKED_DOMAINS = ("media_player", "camera", "cover", "climate", "vacuum", "alarm_control_panel", "lock", "fan")
EXCLUDED_DOMAINS = {"device_tracker", "sensor", "binary_sensor", "switch", "light"}


def _domain(entity_id: str) -> str:
    return entity_id.split(".", 1)[0]


def _device_info(info) -> tuple[str | None, str | None, str | None]:
    """Accepte les lignes VAO-11 (2 champs) et V3.6 (3 champs avec fabricant)."""
    if not isinstance(info, (tuple, list)):
        return None, None, None
    if len(info) == 2:
        return info[0], info[1], None
    if len(info) >= 3:
        return info[0], info[1], info[2]
    return None, None, None


def _is_unavailable(state: str | None) -> bool:
    # V3.6: only 'unavailable' counts as outage for HA/Meross devices; 'unknown' is not an outage.
    return state == "unavailable"


def derive_meross_components(states: list[dict], devices: dict[str, tuple[str | None, str | None, str | None]],
                             now: datetime) -> list[CheckResult]:
    """One component per Meross device (manufacturer contains 'meross', case-insensitive).

    devices: {entity_id: (device_id, device_name, manufacturer)}.
    Component code: meross:<primary_entity_id> (stable, sorted by entity_id within device).
    """
    by_device: dict[str, dict] = {}
    for st in states:
        eid = st.get("entity_id")
        if not isinstance(eid, str):
            continue
        info = devices.get(eid)
        if not info:
            continue
        device_id, device_name, manufacturer = _device_info(info)
        if not device_id or not manufacturer or "meross" not in manufacturer.lower():
            continue
        bucket = by_device.setdefault(device_id, {"name": device_name or device_id, "entities": []})
        bucket["entities"].append((eid, st.get("state")))
        if device_name:
            bucket["name"] = device_name
    results: list[CheckResult] = []
    for device_id, data in sorted(by_device.items()):
        entities = sorted(data["entities"], key=lambda x: x[0])
        total = len(entities)
        unavailable = sum(1 for _eid, s in entities if _is_unavailable(s))
        primary = entities[0][0]
        ok = unavailable == 0
        detail = None if ok else f"{unavailable}/{total} indisponible"
        results.append(CheckResult(
            component=f"meross:{primary}",
            ok=ok,
            detail=detail,
            metrics={"entities": total, "unavailable": unavailable},
            checked_at=now,
            label=data["name"],
        ))
    return results


def derive_ha_device_components(states: list[dict], devices: dict[str, tuple[str | None, str | None, str | None]],
                                now: datetime) -> list[CheckResult]:
    """One component per HA device that has at least one tracked-domain entity (VAO-52).

    Primary entity: first by TRACKED_DOMAINS priority, then entity_id. State is ok if primary
    is not unavailable/unknown; if primary missing, fallback to any tracked entity responding.
    off/not_home count as online. Two-cycle confirmation is handled by the caller.
    """
    priority = {d: i for i, d in enumerate(TRACKED_DOMAINS)}
    by_device: dict[str, dict] = {}
    for st in states:
        eid = st.get("entity_id")
        if not isinstance(eid, str):
            continue
        dom = _domain(eid)
        if dom not in priority:
            continue
        info = devices.get(eid)
        if not info:
            continue
        device_id, device_name, _manufacturer = _device_info(info)
        if not device_id:
            continue
        bucket = by_device.setdefault(device_id, {"name": device_name or device_id, "entities": []})
        bucket["entities"].append((eid, dom, st.get("state")))
        if device_name:
            bucket["name"] = device_name
    unavailable_states = {"unavailable", "unknown"}
    results: list[CheckResult] = []
    for device_id, data in sorted(by_device.items()):
        entities = data["entities"]
        entities_sorted = sorted(entities, key=lambda x: (priority.get(x[1], 999), x[0]))
        primary_eid, _dom, primary_state = entities_sorted[0]
        primary_ok = primary_state not in unavailable_states
        ok = primary_ok
        if not primary_ok:
            # fallback: at least one tracked entity responds
            ok = any(s not in unavailable_states for _e, _d, s in entities_sorted)
        total = len(entities)
        unavailable = sum(1 for _e, _d, s in entities if s in unavailable_states)
        detail = None if ok else f"{unavailable}/{total} indisponible"
        results.append(CheckResult(
            component=f"ha:{device_id}",
            ok=ok,
            detail=detail,
            metrics={"entities": total, "unavailable": unavailable, "primary": primary_eid},
            checked_at=now,
            label=data["name"],
        ))
    return results


class DeviceOutageTracker:
    """VAO-52 : anti-clignotement en mémoire, remis à zéro au redémarrage de l'agent.

    Un appareil n'est déclaré hors ligne qu'au second cycle consécutif indisponible ; le premier
    cycle disponible ferme immédiatement la série.
    """

    def __init__(self, confirm_cycles: int = 2) -> None:
        self._confirm = max(1, confirm_cycles)
        self._fails: dict[str, int] = {}

    def update(self, component: str, ok: bool) -> bool:
        """Return the effective state: True until `confirm_cycles` consecutive failures."""
        if ok:
            self._fails.pop(component, None)
            return True
        count = self._fails.get(component, 0) + 1
        self._fails[component] = count
        return count < self._confirm

    def forget_missing(self, seen: set[str]) -> None:
        for component in list(self._fails):
            if component not in seen:
                self._fails.pop(component, None)
