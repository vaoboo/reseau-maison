"""VAO-11 : cache mémoire des appareils Home Assistant, lu seulement par /entities."""
from __future__ import annotations

import asyncio
import logging
import time
from typing import Awaitable, Callable, Iterable

from reseau_agent.collectors.home_assistant import HaUnreachable

log = logging.getLogger("reseau_agent.devices")

Devices = dict[str, tuple[str | None, str | None]]

MAX_AGE_SECONDS = 600.0  # relu au plus toutes les 10 minutes
MIN_GAP_SECONDS = 60.0  # jamais deux lectures à moins d'une minute (entité inconnue, échec)


class DeviceCache:
    """Keep the last device mapping read from Home Assistant.

    A read happens when there is no mapping yet, when it is 10 minutes old, or when an entity is unknown to it,
    but never less than a minute after the previous attempt (successful or not). A failed read keeps the last
    known mapping. Logs carry neither the token nor the Home Assistant address."""

    def __init__(self, fetch: Callable[[], Awaitable[Devices]], now: Callable[[], float] = time.monotonic,
                 max_age: float = MAX_AGE_SECONDS, min_gap: float = MIN_GAP_SECONDS) -> None:
        self._fetch = fetch
        self._now = now
        self._max_age = max_age
        self._min_gap = min_gap
        self._devices: Devices | None = None
        self._read_at: float | None = None
        self._attempt_at: float | None = None
        self._lock = asyncio.Lock()

    def _wanted(self, entity_ids: list[str], now: float) -> bool:
        if self._attempt_at is not None and now - self._attempt_at < self._min_gap:
            return False
        if self._devices is None or self._read_at is None or now - self._read_at >= self._max_age:
            return True
        return any(e not in self._devices for e in entity_ids)

    async def lookup(self, entity_ids: Iterable[str]) -> tuple[Devices, bool]:
        """(mapping, devices_known): devices_known is True once a read has succeeded."""
        ids = list(entity_ids)
        async with self._lock:
            now = self._now()
            if self._wanted(ids, now):
                self._attempt_at = now
                try:
                    self._devices = await self._fetch()
                    self._read_at = now
                except HaUnreachable as exc:
                    log.warning("appareils Home Assistant illisibles (%s), dernier résultat gardé",
                                f"HTTP {exc.status_code}" if exc.status_code else "injoignable ou réponse illisible")
                except Exception as exc:  # jamais de 503 pour les appareils
                    log.warning("appareils Home Assistant : erreur inattendue (%s)", type(exc).__name__)
            if self._devices is None:
                return {}, False
            return dict(self._devices), True
