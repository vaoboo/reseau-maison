"""Point d'entrée : python -m reseau_agent.main --config config.toml"""
from __future__ import annotations

import argparse
import asyncio
import json
import logging
from dataclasses import dataclass, field
from functools import partial
from datetime import datetime, timedelta, timezone

import httpx
import uvicorn

from reseau_agent.alerts import AlertTracker
from reseau_agent.app_events import AppEventStore, EntityDownTracker
from reseau_agent.api import create_app
from reseau_agent.collectors.deco import AUTH_ERROR, DecoCollector
from reseau_agent.collectors.freebox import FreeboxCollector, speed_from_result
from reseau_agent.collectors.home_assistant import DEVICES_BACKGROUND_TIMEOUT_SECONDS, HomeAssistantClient
from reseau_agent.collectors.tapo import tapo_check
from reseau_agent.config import Config, load_config
from reseau_agent.device_components import (
    DeviceOutageTracker, derive_ha_device_components, derive_meross_components,
)
from reseau_agent.devices import DeviceCache
from reseau_agent.entities import parse_states
from reseau_agent.models import CheckResult, NetworkSnapshot
from reseau_agent.network import find_new_named_devices, list_devices_for_api, merge_snapshots, record_snapshot
from reseau_agent.notify import NtfyNotifier
from reseau_agent.stats import StatsService
from reseau_agent.store import Store
from reseau_agent.timeutil import from_iso, to_iso

log = logging.getLogger("reseau_agent")

CYCLE_SECONDS = 60
NETWORK_SECONDS = 300
NETWORK_RETRY_AFTER_RIGHTS = 3600
NETWORK_RETRY_AFTER_AUTH = 3600
BASELINE_BACKDATE = timedelta(hours=25)
PURGE_HOUR = 3
NETWORK_SEEN_KEY = "network_seen_macs"
NETWORK_ALERTED_KEY = "network_alerted_macs"
DECO_BASELINE_KEY = "network_deco_baseline"


@dataclass
class Deps:
    store: Store
    ha: HomeAssistantClient
    freebox: FreeboxCollector
    tracker: AlertTracker
    notifier: NtfyNotifier
    tapo_entities: list[str]
    entity_exclude: list[str] = field(default_factory=list)
    device_details: DeviceCache | None = None  # V3.6: evenements et fabricants du registre HA
    device_outages: DeviceOutageTracker = field(default_factory=DeviceOutageTracker)
    network_next_at: float = 0.0
    network_baseline_loaded: bool = False
    app_events: AppEventStore | None = None  # VAO-92 : canal applicatif, alimenté par le cycle
    deco: DecoCollector | None = None
    freebox_network_next_at: float = 0.0
    deco_network_next_at: float = 0.0
    deco_baseline_loaded: bool = False


def format_duration(delta: timedelta) -> str:
    minutes = int(delta.total_seconds() // 60)
    hours, rest = divmod(minutes, 60)
    if hours == 0:
        return f"{rest} min"
    return f"{hours} h" if rest == 0 else f"{hours} h {rest:02d}"


async def _isolated(component: str, coro, now: datetime) -> CheckResult:
    """Une exception inattendue d'un collecteur ne doit pas annuler tout le cycle."""
    try:
        return await coro
    except Exception:
        log.exception("collecteur %s en erreur", component)
        return CheckResult(component, False, "erreur", {}, now)


def _load_mac_set(store: Store, key: str) -> set[str]:
    raw = store.get_kv(key)
    if not raw:
        return set()
    try:
        data = json.loads(raw)
    except Exception:
        return set()
    if not isinstance(data, list):
        return set()
    return {v for v in data if isinstance(v, str)}


def _save_mac_set(store: Store, key: str, values: set[str]) -> None:
    store.set_kv(key, json.dumps(sorted(values)))


async def _poll_freebox(deps: Deps, now: datetime, loop_time: float) -> NetworkSnapshot | None:
    try:
        snapshot = await deps.freebox.fetch_network(now)
    except Exception:
        log.exception("échec du sondage réseau Freebox")
        return None
    if not snapshot.ok and snapshot.error == "droits Réseau/DHCP insuffisants":
        deps.freebox_network_next_at = loop_time + NETWORK_RETRY_AFTER_RIGHTS
    return snapshot


async def _poll_deco(deps: Deps, now: datetime, loop_time: float) -> NetworkSnapshot | None:
    try:
        snapshot = await deps.deco.fetch_network(now)
    except Exception:
        log.exception("échec du sondage réseau Deco")
        return None
    if not snapshot.ok and snapshot.error == AUTH_ERROR:
        deps.deco_network_next_at = loop_time + NETWORK_RETRY_AFTER_AUTH
    return snapshot


async def maybe_poll_network(deps: Deps, now: datetime, loop_time: float) -> None:
    if loop_time < deps.network_next_at:
        return
    deps.network_next_at = loop_time + NETWORK_SECONDS
    polls = []
    if loop_time >= deps.freebox_network_next_at:
        polls.append(("freebox", _poll_freebox(deps, now, loop_time)))
    if deps.deco is not None and loop_time >= deps.deco_network_next_at:
        polls.append(("deco", _poll_deco(deps, now, loop_time)))
    if not polls:
        return
    results = await asyncio.gather(*(coro for _, coro in polls))
    # Une source qui plante ne laisse aucune trace ce cycle-là (comportement d'avant).
    polled = [(name, result) for (name, _), result in zip(polls, results) if result is not None]
    if not polled:
        return
    sources = [
        {"name": name, "ok": result.ok, "error": result.error, "polled_at": to_iso(result.polled_at)}
        for name, result in polled
    ]
    # Le nom choisi dans l'app Deco prime sur celui de la Freebox : Deco d'abord.
    by_name = dict(polled)
    priority = [by_name[name] for name in ("deco", "freebox") if name in by_name]
    merged = merge_snapshots(priority, now)
    first_deco = (
        not deps.deco_baseline_loaded
        and any(name == "deco" and result.ok for name, result in polled)
    )
    try:
        seen_before = record_snapshot(
            deps.store, merged,
            first_seen_at=now - BASELINE_BACKDATE if first_deco else None,
            sources=sources,
        )
    except Exception:
        log.exception("échec enregistrement réseau")
        return
    if first_deco:
        deps.deco_baseline_loaded = True
        deps.store.set_kv(DECO_BASELINE_KEY, "1")
        return
    if not merged.ok:
        return
    known = _load_mac_set(deps.store, NETWORK_SEEN_KEY)
    # First successful poll primes baseline silently (plan: "appareil déjà présent au premier passage n'est jamais annoncé").
    if not known and not deps.network_baseline_loaded:
        _save_mac_set(deps.store, NETWORK_SEEN_KEY, {d.mac for d in merged.devices})
        deps.network_baseline_loaded = True
        return
    deps.network_baseline_loaded = True
    new_devices = find_new_named_devices(merged, seen_before)
    alerted = _load_mac_set(deps.store, NETWORK_ALERTED_KEY)
    to_alert = [d for d in new_devices if d.mac not in alerted]
    if to_alert:
        names = ", ".join(sorted({d.hostname for d in to_alert if d.hostname}))
        msg = f"Nouvel appareil détecté sur le réseau : {names}"
        if await deps.notifier.send("Nouvel appareil réseau", msg):
            alerted.update(d.mac for d in to_alert)
            _save_mac_set(deps.store, NETWORK_ALERTED_KEY, alerted)
            if deps.app_events is not None:  # VAO-92 : même événement sur le canal applicatif
                for d in to_alert:
                    deps.app_events.append({"kind": "network", "title": "Nouvel appareil réseau",
                        "body": msg, "entity_id": None, "mac": d.mac, "created_at": to_iso(now)})
    known.update(d.mac for d in merged.devices)
    _save_mac_set(deps.store, NETWORK_SEEN_KEY, known)


async def run_cycle(deps: Deps, now: datetime, loop_time: float | None = None) -> None:
    ha_result, freebox_result = await asyncio.gather(
        _isolated("home_assistant", deps.ha.check(now), now),
        _isolated("freebox", deps.freebox.check(now), now),
    )
    states = deps.ha.last_states if ha_result.ok else None
    if states is not None:
        tapo_result = tapo_check(states, deps.tapo_entities, now)
    else:
        tapo_result = CheckResult(
            "tapo", False, "inconnu (Home Assistant injoignable)",
            {"online": 0, "total": len(deps.tapo_entities)}, now,
        )
    # V3.6 (VAO-50/52): le registre d'appareils est déjà en cache ; aucun appel réseau supplémentaire
    # n'est fait ici quand le cache n'est pas fourni (tests et anciens appelants).
    device_rows: dict[str, tuple] = {}
    devices_known = False
    if states is not None and deps.device_details is not None:
        device_rows, devices_known = await deps.device_details.lookup_details(
            [s.get("entity_id") for s in states if isinstance(s, dict)]
        )
    meross = derive_meross_components(states or [], device_rows, now) if devices_known else []
    ha_components = []
    if devices_known:
        derived = derive_ha_device_components(states or [], device_rows, now)
        # Anti-clignotement (VAO-52) : la valeur effective (après confirm_cycles cycles
        # consécutifs d'indisponibilité) prime sur l'état brut de la dérivation.
        ha_components = [
            CheckResult(
                c.component,
                deps.device_outages.update(c.component, c.ok),
                c.detail,
                c.metrics,
                c.checked_at,
                c.label,
            )
            for c in derived
        ]

    try:
        entities = parse_states(states, deps.entity_exclude) if states is not None else None
        # VAO-76 : « aucune sélection n'existe » (aucune clé) garde le comportement historique ; dès qu'une
        # sélection existe, même vide, l'agent ne suit que son union (PUT [] arrête donc la collecte).
        has_selection = bool(deps.store.followed_devices())
        union = deps.store.followed_union()
        if states:
            # VAO-76 : une entité disparue de Home Assistant quitte toutes les sélections. Liste HA brute :
            # une entité exclue par configuration existe toujours côté HA et ne doit pas être purgée.
            # Garde `if states` : une réponse HA vide ne doit jamais vider toutes les sélections.
            deps.store.prune_followed({
                s["entity_id"] for s in states
                if isinstance(s, dict) and isinstance(s.get("entity_id"), str)
            })
            has_selection = bool(deps.store.followed_devices())
            union = deps.store.followed_union()
        if entities is not None and has_selection:
            entities = [e for e in entities if e.entity_id in union]
        deps.store.record_cycle(
            now, [ha_result, freebox_result, tapo_result, CheckResult("agent", True, None, {}, now)],
            speed_from_result(freebox_result), entities,
        )
        # VAO-76 : même règle pour les composants d'appareils (HA par appareil, Meross par entité principale).
        if has_selection:
            followed_device_ids = {
                device_rows[e][0] for e in union if e in device_rows and device_rows[e][0]
            }
            meross = [c for c in meross if c.component.removeprefix("meross:") in union]
            ha_components = [
                c for c in ha_components if c.component.removeprefix("ha:") in followed_device_ids
            ]
        deps.store.record_components(now, meross, known_prefix="meross:" if devices_known else None)
        deps.store.record_components(now, ha_components, known_prefix="ha:" if devices_known else None)
    except Exception:
        # Une panne de stockage ne doit jamais empêcher l'évaluation de l'alerte.
        log.exception("échec de l'enregistrement du cycle")

    # VAO-92 : entités indisponibles durablement (opt-in + seuil côté agent), sur les états HA bruts.
    if deps.app_events is not None and states is not None:
        try:
            unavailable: dict[str, datetime | None] = {}
            for s in parse_states(states, deps.entity_exclude):
                if s.state == "unavailable":
                    since = None
                    if s.last_changed:
                        try:
                            since = from_iso(s.last_changed)
                        except Exception:
                            since = None
                    unavailable[s.entity_id] = since
            EntityDownTracker(deps.app_events).update(now, unavailable)
        except Exception:
            log.exception("échec du suivi d'indisponibilité des entités (VAO-92)")

    if loop_time is None:
        loop_time = asyncio.get_running_loop().time()
    try:
        await maybe_poll_network(deps, now, loop_time)
    except Exception:
        log.exception("échec du sondage réseau")

    # VAO-55 : enregistrer l'état de l'agent dans la table dédiée
    # statut : 'ok' si HA joignable, 'error' si défaillance, 'offline' si injoignable
    if ha_result.ok:
        agent_status = "ok"
        agent_error_count = 0
    elif ha_result.detail == "erreur":
        # Échec inattendu du collecteur (_isolated) ; « injoignable »/jeton refusé = offline ci-dessous.
        agent_status = "error"
        agent_error_count = deps.tracker.fail_count + 1
    else:
        agent_status = "offline"
        agent_error_count = deps.tracker.fail_count
    try:
        deps.store.record_agent_status(now, agent_status, agent_error_count)
    except Exception:
        # VAO-55 (V3.7) : une panne de stockage ne doit jamais interrompre le cycle.
        log.exception("échec de l'enregistrement de l'état de l'agent")

    alert = deps.tracker.update(now, ha_result.ok)
    if alert is None:
        return
    if alert.kind == "down" and deps.app_events is not None:
        # VAO-92 : coupure seule sur le canal app (pas de notification de retour en ligne).
        deps.app_events.append({"kind": "component", "title": "Home Assistant hors ligne",
            "body": f"Home Assistant est hors ligne depuis {format_duration(now - alert.since)}",
            "entity_id": None, "mac": None, "created_at": to_iso(now)})
    if alert.kind == "down":
        title = "Home Assistant hors ligne"
        message = f"Home Assistant est hors ligne depuis {format_duration(now - alert.since)}"
    else:
        title = "Home Assistant de nouveau en ligne"
        message = "Home Assistant est de nouveau en ligne"
    if await deps.notifier.send(title, message):
        deps.tracker.confirm_sent(alert)


async def collect_loop(deps: Deps) -> None:
    """Cadence fixe : on dort jusqu'au prochain multiple de la période."""
    loop = asyncio.get_running_loop()
    next_tick = loop.time()
    while True:
        try:
            await run_cycle(deps, datetime.now(timezone.utc), loop.time())
        except Exception:
            log.exception("échec du cycle de collecte")
        next_tick += CYCLE_SECONDS
        delay = next_tick - loop.time()
        if delay < 0:  # cycle trop long ou veille : repartir de maintenant
            next_tick = loop.time()
            delay = 0
        await asyncio.sleep(delay)


def seconds_until_next_run(now_local: datetime, hour: int = PURGE_HOUR) -> float:
    """Secondes avant la prochaine occurrence de `hour`:00 (heure locale, naïve)."""
    target = now_local.replace(hour=hour, minute=0, second=0, microsecond=0)
    if target <= now_local:
        target += timedelta(days=1)
    return (target - now_local).total_seconds()


async def purge_loop(store: Store, keep_days: int) -> None:
    while True:
        await asyncio.sleep(seconds_until_next_run(datetime.now()))
        try:
            cutoff = datetime.now(timezone.utc) - timedelta(days=keep_days)
            report = store.purge(cutoff)
            log.info("purge : %s", report)
        except Exception:
            log.exception("échec de la purge")


async def preload_devices(devices: DeviceCache) -> None:
    """VAO-12 : lire les appareils dès le démarrage, pour que le premier /entities les ait déjà."""
    await devices.preload()


async def serve(cfg: Config) -> None:
    store = Store(cfg.db_path)
    async with httpx.AsyncClient(timeout=10.0) as http:
        ha = HomeAssistantClient(cfg.ha_url, cfg.ha_token, http)
        freebox = FreeboxCollector(cfg.freebox_host, cfg.freebox_app_id, cfg.freebox_app_token, http)
        deco = DecoCollector(cfg.deco_host, cfg.deco_password, http) if cfg.deco_host else None
        deps = Deps(
            store=store,
            ha=ha,
            freebox=freebox,
            tracker=AlertTracker(store, alert_after=timedelta(minutes=cfg.alert_after_minutes)),
            notifier=NtfyNotifier(cfg.ntfy_server, cfg.ntfy_topic, http),
            tapo_entities=cfg.tapo_entities,
            entity_exclude=cfg.entity_exclude,
            app_events=AppEventStore(store),
            deco=deco,
        )
        deps.deco_baseline_loaded = store.get_kv(DECO_BASELINE_KEY) == "1"
        store.start_observation(datetime.now(timezone.utc))
        stats = StatsService(store, cfg.timezone, cfg.keep_days, now=lambda: datetime.now(timezone.utc))
        # VAO-11 : appareils lus seulement par /entities (cache de 10 min), jamais par le cycle de 60 s.
        # VAO-12 : lectures en tâche de fond avec un délai de 20 s, préchargées au démarrage.
        devices = DeviceCache(partial(ha.fetch_devices, timeout=DEVICES_BACKGROUND_TIMEOUT_SECONDS))
        # V3.6 : même registre, avec fabricant, pour les composants Meross/HA (rempli au premier cycle).
        device_details = DeviceCache(
            partial(ha.fetch_device_details, timeout=DEVICES_BACKGROUND_TIMEOUT_SECONDS)
        )
        deps.device_details = device_details
        app = create_app(cfg.api_token, store.latest, ha.fetch_states, stats, cfg.keep_days,
                         get_devices=devices.lookup,
                         get_network=lambda: list_devices_for_api(store, stats, datetime.now(timezone.utc), cfg.keep_days),
                         get_agent_status=store.get_agent_status,
                         followed_get=store.followed,
                         followed_set=store.set_followed,
                         set_network_profile=lambda mac, fields: store.set_network_profile(
                             mac, fields, datetime.now(timezone.utc)),
                         app_events=deps.app_events)
        server = uvicorn.Server(
            uvicorn.Config(app, host=cfg.bind_host, port=cfg.port, log_level="info")
        )
        tasks = [
            asyncio.create_task(collect_loop(deps)),
            asyncio.create_task(purge_loop(store, cfg.keep_days)),
            asyncio.create_task(preload_devices(devices)),
        ]
        try:
            await server.serve()
        finally:
            for t in tasks:
                t.cancel()
            await asyncio.gather(*tasks, return_exceptions=True)
            await devices.aclose()
            if device_details._running():  # une lecture V3.6 encore en cours seulement
                await device_details.aclose()


def setup_logging() -> None:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    # httpx journalise chaque URL en INFO : le canal ntfy (secret) y figurerait.
    for name in ("httpx", "httpcore"):
        logging.getLogger(name).setLevel(logging.WARNING)


def main() -> None:
    parser = argparse.ArgumentParser(prog="reseau_agent")
    parser.add_argument("--config", default="config.toml")
    args = parser.parse_args()
    setup_logging()
    asyncio.run(serve(load_config(args.config)))


if __name__ == "__main__":
    main()
