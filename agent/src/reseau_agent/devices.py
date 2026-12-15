"""VAO-11 : cache mémoire des appareils Home Assistant, lu seulement par /entities.

VAO-12 : la lecture se fait toujours dans une tâche de fond ; /entities n'attend jamais plus de
LOOKUP_WAIT_SECONDS ; le démarrage de l'agent précharge les appareils (preload)."""
from __future__ import annotations

import asyncio
import logging
import time
from typing import Awaitable, Callable, Iterable

from reseau_agent.collectors.home_assistant import HaUnreachable

log = logging.getLogger("reseau_agent.devices")

# VAO-11: 2-tuples (device_id, device_name) for /entities.
# V3.6: 3-tuples add manufacturer, 4-tuples also add normalized MACs (VAO-50/51/52).
Devices = dict[str, tuple]

MAX_AGE_SECONDS = 600.0  # relu au plus toutes les 10 minutes
MIN_GAP_SECONDS = 60.0  # jamais deux lectures à moins d'une minute (entité inconnue, échec)
LOOKUP_WAIT_SECONDS = 5.0  # VAO-12 : attente maximale d'une lecture en cours pendant /entities


class DeviceCache:
    """Keep the last device mapping read from Home Assistant.

    A read happens when there is no mapping yet, when it is 10 minutes old, or when an entity is unknown to it,
    but never less than a minute after the previous attempt (successful or not), and never while another read is
    running. Reads run in a background task: lookup waits at most `wait` seconds, then answers with the last known
    mapping while the read goes on. A failed read keeps the last known mapping. Logs carry neither the token nor
    the Home Assistant address."""

    def __init__(self, fetch: Callable[[], Awaitable[dict]], now: Callable[[], float] = time.monotonic,
                 max_age: float = MAX_AGE_SECONDS, min_gap: float = MIN_GAP_SECONDS,
                 wait: float = LOOKUP_WAIT_SECONDS,
                 sleep: Callable[[float], Awaitable[None]] = asyncio.sleep) -> None:
        self._fetch = fetch
        self._now = now
        self._max_age = max_age
        self._min_gap = min_gap
        self._wait = wait
        self._sleep = sleep
        self._devices: dict | None = None
        self._read_at: float | None = None
        self._attempt_at: float | None = None
        self._task: asyncio.Task | None = None

    def _wanted(self, entity_ids: list[str], now: float) -> bool:
        if self._attempt_at is not None and now - self._attempt_at < self._min_gap:
            return False
        if self._devices is None or self._read_at is None or now - self._read_at >= self._max_age:
            return True
        return any(e not in self._devices for e in entity_ids)

    def _running(self) -> bool:
        return self._task is not None and not self._task.done()

    def _start_if_wanted(self, entity_ids: list[str]) -> None:
        now = self._now()
        if not self._running() and self._wanted(entity_ids, now):
            self._attempt_at = now
            self._task = asyncio.create_task(self._read(now))

    async def _read(self, started: float) -> None:
        try:
            devices = await self._fetch()
        except HaUnreachable as exc:
            log.warning("appareils Home Assistant illisibles (%s), dernier résultat gardé", exc.reason())
            return
        except Exception as exc:  # jamais de 503 pour les appareils
            log.warning("appareils Home Assistant : erreur inattendue (%s)", type(exc).__name__)
            return
        self._devices = devices
        self._read_at = started

    async def refresh(self) -> bool:
        """Read now if a read is due (or join the one running), without time limit. True once devices are known."""
        self._start_if_wanted([])
        if self._task is not None:
            await asyncio.shield(self._task)
        return self._devices is not None

    async def preload(self) -> None:
        """Startup read (VAO-12); after a failure, a single new attempt one minute later."""
        if await self.refresh():
            return
        await self._sleep(self._min_gap)
        await self.refresh()

    async def aclose(self) -> None:
        """Cancel the read in progress (agent shutdown)."""
        if self._running():
            self._task.cancel()
            await asyncio.gather(self._task, return_exceptions=True)

    async def _lookup_rows(self, entity_ids: Iterable[str]) -> tuple[dict, bool]:
        self._start_if_wanted(list(entity_ids))
        if self._running():
            # asyncio.wait n'annule pas la lecture : passé le délai, elle continue en fond.
            await asyncio.wait({self._task}, timeout=self._wait)
        if self._devices is None:
            return {}, False
        return dict(self._devices), True

    async def lookup(self, entity_ids: Iterable[str]) -> tuple[dict, bool]:
        """(mapping, devices_known): VAO-11/12 contract, only (device_id, device_name)."""
        rows, known = await self._lookup_rows(entity_ids)
        return ({eid: (row[0], row[1]) for eid, row in rows.items()}, known)

    async def lookup_details(self, entity_ids: Iterable[str]) -> tuple[dict, bool]:
        """V3.6 : même lecture bornée, mais conserve fabricant et MAC de l'appareil."""
        return await self._lookup_rows(entity_ids)

    def snapshot(self) -> tuple[dict, bool]:
        """Return last known mapping without triggering a read (used by the collector cycle)."""
        if self._devices is None:
            return {}, False
        return dict(self._devices), True
