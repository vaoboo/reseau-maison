from datetime import datetime

from reseau_agent.models import CheckResult

# Same rule as the entities (E4): `unknown` is not an outage, only `unavailable` (or a missing entity) is.
_OFFLINE_STATES = {"unavailable"}


def tapo_check(states: list[dict], entity_ids: list[str], now: datetime) -> CheckResult:
    by_id = {s.get("entity_id"): s.get("state") for s in states if isinstance(s, dict)}
    total = len(entity_ids)
    offline_ids = sorted(e for e in entity_ids if e not in by_id or by_id[e] in _OFFLINE_STATES)
    online = total - len(offline_ids)
    return CheckResult(
        "tapo", online == total, f"{online}/{total} en ligne",
        {"online": online, "total": total, "offline_ids": offline_ids}, now,
    )
