"""Point d'entrée : python -m reseau_agent.main --config config.toml"""
from __future__ import annotations

import argparse
import asyncio
import logging
from dataclasses import dataclass, field
from functools import partial
from datetime import datetime, timedelta, timezone

import httpx
import uvicorn

from reseau_agent.alerts import AlertTracker
from reseau_agent.api import create_app
from reseau_agent.collectors.freebox import FreeboxCollector, speed_from_result
from reseau_agent.collectors.home_assistant import DEVICES_BACKGROUND_TIMEOUT_SECONDS, HomeAssistantClient
from reseau_agent.collectors.tapo import tapo_check
from reseau_agent.config import Config, load_config
from reseau_agent.devices import DeviceCache
from reseau_agent.entities import parse_states
from reseau_agent.models import CheckResult
from reseau_agent.notify import NtfyNotifier
from reseau_agent.stats import StatsService
from reseau_agent.store import Store

log = logging.getLogger("reseau_agent")

CYCLE_SECONDS = 60
PURGE_HOUR = 3


@dataclass
class Deps:
    store: Store
    ha: HomeAssistantClient
    freebox: FreeboxCollector
    tracker: AlertTracker
    notifier: NtfyNotifier
    tapo_entities: list[str]
    entity_exclude: list[str] = field(default_factory=list)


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


async def run_cycle(deps: Deps, now: datetime) -> None:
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
    try:
        entities = parse_states(states, deps.entity_exclude) if states is not None else None
        deps.store.record_cycle(
            now, [ha_result, freebox_result, tapo_result, CheckResult("agent", True, None, {}, now)],
            speed_from_result(freebox_result), entities,
        )
    except Exception:
        # Une panne de stockage ne doit jamais empêcher l'évaluation de l'alerte.
        log.exception("échec de l'enregistrement du cycle")

    alert = deps.tracker.update(now, ha_result.ok)
    if alert is None:
        return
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
            await run_cycle(deps, datetime.now(timezone.utc))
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
        deps = Deps(
            store=store,
            ha=ha,
            freebox=FreeboxCollector(cfg.freebox_host, cfg.freebox_app_id, cfg.freebox_app_token, http),
            tracker=AlertTracker(store, alert_after=timedelta(minutes=cfg.alert_after_minutes)),
            notifier=NtfyNotifier(cfg.ntfy_server, cfg.ntfy_topic, http),
            tapo_entities=cfg.tapo_entities,
            entity_exclude=cfg.entity_exclude,
        )
        store.start_observation(datetime.now(timezone.utc))
        stats = StatsService(store, cfg.timezone, cfg.keep_days, now=lambda: datetime.now(timezone.utc))
        # VAO-11 : appareils lus seulement par /entities (cache de 10 min), jamais par le cycle de 60 s.
        # VAO-12 : lectures en tâche de fond avec un délai de 20 s, préchargées au démarrage.
        devices = DeviceCache(partial(ha.fetch_devices, timeout=DEVICES_BACKGROUND_TIMEOUT_SECONDS))
        app = create_app(cfg.api_token, store.latest, ha.fetch_states, stats, cfg.keep_days,
                         get_devices=devices.lookup)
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
