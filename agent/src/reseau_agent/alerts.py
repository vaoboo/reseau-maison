"""Suivi d'alerte Home Assistant (down / recovered), état persisté dans kv."""
from __future__ import annotations

import json
from dataclasses import dataclass
from datetime import datetime, timedelta, timezone
from typing import Literal

from reseau_agent.store import Store

_KEY = "alert_state"


@dataclass(frozen=True)
class Alert:
    kind: Literal["down", "recovered"]
    since: datetime  # premier échec de la série


def _iso(dt: datetime) -> str:
    return dt.astimezone(timezone.utc).isoformat()


class AlertTracker:
    def __init__(self, store: Store, failures_to_down: int = 3,
                 alert_after: timedelta = timedelta(minutes=60),
                 gap_reset: timedelta = timedelta(minutes=10)) -> None:
        self._store = store
        self._n = failures_to_down
        self._after = alert_after
        self._gap = gap_reset
        self._last_check: datetime | None = None
        self._fails = 0
        self._first: datetime | None = None
        self._down_confirmed = False
        self._pending: str | None = None  # "down" | "recovered" | None
        raw = store.get_kv(_KEY)
        if raw:
            d = json.loads(raw)
            self._fails = int(d.get("fails", 0))
            first = d.get("first_failure")
            self._first = datetime.fromisoformat(first) if first else None
            self._down_confirmed = bool(d.get("down_confirmed", False))
            self._pending = d.get("pending")
            last = d.get("last_check")
            self._last_check = datetime.fromisoformat(last) if last else None

    @property
    def fail_count(self) -> int:
        """VAO-55 (V3.7) : échecs consécutifs courants, sans exposer l'état interne."""
        return self._fails

    def _save(self) -> None:
        self._store.set_kv(_KEY, json.dumps({
            "fails": self._fails,
            "first_failure": _iso(self._first) if self._first else None,
            "down_confirmed": self._down_confirmed,
            "pending": self._pending,
            "last_check": _iso(self._last_check) if self._last_check else None,
        }))

    def _reset(self) -> None:
        self._fails = 0
        self._first = None
        self._down_confirmed = False
        self._pending = None

    def _alert(self, kind: Literal["down", "recovered"]) -> Alert:
        assert self._first is not None
        return Alert(kind, since=self._first)

    def update(self, now: datetime, ha_ok: bool) -> Alert | None:
        if (self._last_check is not None and not self._down_confirmed
                and now - self._last_check > self._gap):
            self._reset()  # série périmée : "d'affilée" borné dans le temps
        result = self._step(now, ha_ok)
        self._last_check = now
        self._save()
        return result

    def _step(self, now: datetime, ha_ok: bool) -> Alert | None:
        if ha_ok:
            if not self._down_confirmed:
                self._reset()  # panne courte ou down jamais confirmé : silence
                return None
            self._pending = "recovered"
            return self._alert("recovered")
        # échec
        if self._down_confirmed:
            self._pending = None  # recovered non confirmé abandonné, panne continue
            return None
        if self._first is None:
            self._first = now
            self._fails = 0
        self._fails += 1
        if self._pending == "down":
            return self._alert("down")
        if self._fails >= self._n and now - self._first >= self._after:
            self._pending = "down"
            return self._alert("down")
        return None

    def confirm_sent(self, alert: Alert) -> None:
        if alert.kind == "down" and self._pending == "down":
            self._down_confirmed = True
            self._pending = None
        elif alert.kind == "recovered" and self._pending == "recovered":
            self._reset()
        self._save()
