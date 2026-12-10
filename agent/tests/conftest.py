from datetime import datetime

from reseau_agent.models import CheckResult


def check(component: str, at: datetime, ok: bool = True, metrics: dict | None = None) -> CheckResult:
    return CheckResult(component=component, ok=ok, detail=None, metrics=metrics or {}, checked_at=at)
