"""Network inventory (VAO-51). IPv4 only (VAO-90), never IPv6."""
from __future__ import annotations

import json
import re
from datetime import datetime, timedelta

from reseau_agent.collectors.mac import is_locally_administered
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot
from reseau_agent.timeutil import to_iso

ABSENT_AFTER = timedelta(days=7)
PURGE_AFTER = timedelta(days=65)
NETWORK_COMPONENT = "network"
NETWORK_PREFIX = "net:"
NETWORK_SOURCES_KEY = "network_sources"
# VAO-90 : personnalisation d'un appareil (nom ≤ 40, icône/pièce = slug, type de connexion borné).
PROFILE_NAME_MAX = 40
PROFILE_SLUG = re.compile(r"^[a-z][a-z0-9_]{0,31}$")
CUSTOM_LINKS = ("wired", "wifi", "other")


def device_code(mac: str) -> str:
    return NETWORK_PREFIX + mac


def display_name(hostname: str | None, vendor: str | None) -> str:
    return hostname or vendor or "Appareil inconnu"


def merge_snapshots(snapshots: list[NetworkSnapshot], now: datetime) -> NetworkSnapshot:
    """Fusionne les sources par MAC ; l'ordre reçu est l'ordre de priorité des noms."""
    merged: dict[str, NetworkDevice] = {}
    for snapshot in snapshots:
        for device in snapshot.devices:
            previous = merged.get(device.mac)
            if previous is None:
                merged[device.mac] = device
                continue
            merged[device.mac] = NetworkDevice(
                mac=device.mac,
                hostname=previous.hostname or device.hostname,
                vendor=previous.vendor or device.vendor,
                link="wifi" if "wifi" in (previous.link, device.link) else previous.link,
                online=previous.online or device.online,
                seen_at=max(previous.seen_at, device.seen_at),
                ip=previous.ip or device.ip,
            )
    ok = any(snapshot.ok for snapshot in snapshots)
    error = None
    if not ok:
        errors = [s.error for s in snapshots if s.error]
        error = " · ".join(errors) if errors else "aucune source réseau"
    return NetworkSnapshot(list(merged.values()), now, ok, error)


def _component_for_device(device: NetworkDevice, seen_before: bool, last_seen_at: datetime) -> CheckResult:
    label = display_name(device.hostname, device.vendor)
    return CheckResult(
        component=device_code(device.mac),
        ok=device.online,
        detail=None if device.online else "hors ligne",
        metrics={"entities": 1, "unavailable": 0 if device.online else 1},
        checked_at=device.seen_at,
        label=label,
    )


def record_snapshot(store, snapshot: NetworkSnapshot, keep_days: int = 65,
                    first_seen_at: datetime | None = None,
                    sources: list[dict] | None = None) -> dict[str, bool]:
    """Persist a network poll. Returns {mac: was_seen_before} for devices in this snapshot."""
    now = snapshot.polled_at
    seen_before = store.upsert_network_devices(snapshot.devices, now, first_seen_at=first_seen_at)
    results = []
    for device in snapshot.devices:
        # seen_before refers to DB state before upsert; keep it for alert logic.
        last_seen_at = device.seen_at
        results.append(_component_for_device(device, seen_before.get(device.mac, False), last_seen_at))
    store.record_components(now, results, known_prefix=None)
    if snapshot.ok:
        net = CheckResult(NETWORK_COMPONENT, True, f"{len(snapshot.devices)} appareils",
                          {"count": len(snapshot.devices)}, now, "Recensement réseau")
    else:
        net = CheckResult(NETWORK_COMPONENT, False, snapshot.error, {}, now, "Recensement réseau")
    store.record_components(now, [net], known_prefix=None)
    store.mark_network_absent(now, ABSENT_AFTER)
    store.purge_network_devices(now - PURGE_AFTER)
    if sources is not None:
        store.set_kv(NETWORK_SOURCES_KEY, json.dumps(sources))
    return seen_before


def clean_network_profile(fields: dict) -> dict:
    """VAO-90 : valide et normalise la personnalisation ; ValueError si un champ est invalide.

    Nom découpé (vide → None, pour revenir au nom automatique), icône/pièce = slug ou None,
    type de connexion ∈ {wired, wifi, other} ou None. Aucune appartenance n'est vérifiée ici :
    une icône ou une pièce inconnue de l'app est conservée et repliée à l'affichage.
    """
    out: dict = {}
    if "custom_name" in fields:
        value = fields["custom_name"]
        if value is not None and not isinstance(value, str):
            raise ValueError("custom_name")
        name = (value or "").strip()
        if len(name) > PROFILE_NAME_MAX:
            raise ValueError("custom_name")
        out["custom_name"] = name or None
    for key in ("icon", "room"):
        if key in fields:
            value = fields[key]
            if value is None:
                out[key] = None
            elif isinstance(value, str) and PROFILE_SLUG.fullmatch(value):
                out[key] = value
            else:
                raise ValueError(key)
    if "custom_link" in fields:
        value = fields["custom_link"]
        if value is not None and value not in CUSTOM_LINKS:
            raise ValueError("custom_link")
        out["custom_link"] = value
    return out


def list_devices_for_api(store, stats, now: datetime, keep_days: int = 65) -> dict:
    """Build /network response: automatic name and detected link stay, IPv4 and profile are added."""
    rows = store.list_network_devices()
    ips = store.network_ips()
    profiles = store.network_profiles()
    latest = store.latest()
    net = latest.get(NETWORK_COMPONENT)
    available = bool(net.ok) if net is not None else False
    error = None if available else (net.detail if net is not None else "jamais sondé")
    polled_at = net.checked_at.isoformat() if net is not None else None
    devices = []
    counts = {"total": 0, "wired": 0, "wifi": 0, "new": 0, "unknown": 0, "silent": 0}
    for row in rows:
        last_seen = datetime.fromisoformat(row["last_seen_at"])
        silent = (now - last_seen) >= ABSENT_AFTER
        online = bool(row["online"]) and not silent
        unknown = not bool(row["hostname"])
        name = display_name(row["hostname"], row["vendor"])
        component = device_code(row["mac"])
        availability_60 = stats.component_availability(component, 60) if stats is not None else None
        # "new" is exposed as "seen in last 24h and no alert baseline concept in API"; keep stable false here
        # except when first seen recently. The alerting logic uses seen_before; API uses first_seen_at freshness.
        first_seen = datetime.fromisoformat(row["first_seen_at"])
        is_new = (now - first_seen) < timedelta(hours=24)
        profile = profiles.get(row["mac"], {})
        item = {
            "name": name,
            "vendor": row["vendor"],
            "link": row["link"],
            "online": online,
            "unknown": unknown,
            "new": is_new,
            "first_seen_at": row["first_seen_at"],
            "last_seen_at": row["last_seen_at"],
            "component": component,
            "availability_60": availability_60,
            "mac": row["mac"],
            "ip": ips.get(row["mac"]),
            "custom_name": profile.get("custom_name"),
            "icon": profile.get("icon"),
            "room": profile.get("room"),
            "custom_link": profile.get("custom_link"),
        }
        if silent:
            counts["silent"] += 1
            # silent devices leave the count but remain in list? plan says "sort du décompte"; keep in payload as silent.
        else:
            counts["total"] += 1
            counts["wired"] += 1 if row["link"] == "wired" else 0
            counts["wifi"] += 1 if row["link"] == "wifi" else 0
            counts["new"] += 1 if is_new else 0
            counts["unknown"] += 1 if unknown else 0
        devices.append(item)
    # order: new, then offline, then name
    devices.sort(key=lambda d: (not d["new"], d["online"], d["name"].lower()))
    return {
        "available": available,
        "error": error,
        "polled_at": polled_at,
        "sources": json.loads(store.get_kv(NETWORK_SOURCES_KEY) or "[]"),
        "counts": counts,
        "devices": devices,
    }


def find_new_named_devices(snapshot: NetworkSnapshot, seen_before: dict[str, bool]) -> list[NetworkDevice]:
    """Newly seen devices with a name, excluding locally administered MACs (guest/random)."""
    out = []
    for device in snapshot.devices:
        if seen_before.get(device.mac, False):
            continue
        if is_locally_administered(device.mac):
            continue
        if not device.hostname:
            continue
        out.append(device)
    return out
