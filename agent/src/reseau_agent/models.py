from dataclasses import dataclass
from datetime import datetime


@dataclass(frozen=True)
class CheckResult:
    component: str  # "freebox" | "home_assistant" | "tapo" | "agent"
    ok: bool
    detail: str | None
    metrics: dict[str, float | int | list[str]]  # Tapo: offline_ids (list of entity_id)
    checked_at: datetime  # UTC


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
