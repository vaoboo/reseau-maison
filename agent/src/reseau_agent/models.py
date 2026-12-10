from dataclasses import dataclass
from datetime import datetime


@dataclass(frozen=True)
class CheckResult:
    component: str  # "freebox" | "home_assistant" | "tapo" | "agent"
    ok: bool
    detail: str | None
    metrics: dict[str, float | int]
    checked_at: datetime  # UTC
