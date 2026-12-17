from dataclasses import dataclass
from datetime import datetime


@dataclass(frozen=True)
class CheckResult:
    component: str  # "freebox" | "home_assistant" | "tapo" | "agent" | "meross:…" | "ha:…" | "net:…"
    ok: bool
    detail: str | None
    metrics: dict[str, float | int | list[str]]  # Tapo: offline_ids (list of entity_id)
    checked_at: datetime  # UTC
    label: str | None = None  # V3.6: lisible name for dynamic components, kept out of metrics_json


@dataclass(frozen=True)
class SpeedSample:
    sampled_at: datetime  # UTC
    rate_down_mbps: float
    rate_up_mbps: float
    line_down_mbps: float | None
    line_up_mbps: float | None


@dataclass(frozen=True)
class EntityState:
    entity_id: str
    friendly_name: str | None
    domain: str
    state: str
    last_changed: str | None = None  # Home Assistant's last_changed, as sent (V3.2-21)


@dataclass(frozen=True)
class NetworkDevice:
    """VAO-51/VAO-90 : un client réseau ; IPv4 seulement, jamais IPv6."""
    mac: str  # normalisée AA:BB:CC:DD:EE:FF
    hostname: str | None
    vendor: str | None
    link: str  # 'wired' | 'wifi'
    online: bool
    seen_at: datetime  # UTC
    ip: str | None = None  # dernière IPv4 connue (VAO-90)


@dataclass(frozen=True)
class NetworkSnapshot:
    """VAO-51 : résultat d'un sondage ; clean state même quand les droits manquent."""
    devices: list[NetworkDevice]
    polled_at: datetime
    ok: bool
    error: str | None
