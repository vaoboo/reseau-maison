from datetime import datetime

from reseau_agent.models import CheckResult

_OFFLINE_STATES = {"unavailable", "unknown"}


def tapo_check(states: list[dict], entity_ids: list[str], now: datetime) -> CheckResult:
    by_id = {s.get("entity_id"): s.get("state") for s in states if isinstance(s, dict)}
    total = len(entity_ids)
    online = sum(
        1 for e in entity_ids if e in by_id and by_id[e] not in _OFFLINE_STATES
    )
    return CheckResult(
        "tapo", online == total, f"{online}/{total} en ligne",
        {"online": online, "total": total}, now,
    )
