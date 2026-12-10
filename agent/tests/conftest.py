from datetime import datetime

from reseau_agent.models import CheckResult


def check(component: str, at: datetime) -> CheckResult:
    return CheckResult(component=component, ok=True, detail=None, metrics={}, checked_at=at)
