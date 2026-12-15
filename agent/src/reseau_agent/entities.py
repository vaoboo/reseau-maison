import re
from fnmatch import fnmatchcase

from reseau_agent.models import EntityState

# VAO-48: /entities never carries a secret. Attribute names, then text values (token in a query string, or a URL
# holding user:password).
_SECRET_NAME = re.compile(r"token|password|secret|api_key", re.IGNORECASE)
# The URL scheme is not matched on purpose: looking for it made the search quadratic on long values.
_SECRET_TEXT = re.compile(r"token=|authsig=|://[^/\s:@]*:[^/\s]*@", re.IGNORECASE)


def _is_secret(value) -> bool:
    return isinstance(value, str) and _SECRET_TEXT.search(value) is not None


def _without_secrets(value):
    """Copy of a JSON value without its secrets; an offending dict entry or list item is dropped whole."""
    if isinstance(value, dict):
        return {k: _without_secrets(v) for k, v in value.items()
                if not _SECRET_NAME.search(k) and not _is_secret(v)}
    if isinstance(value, list):
        return [_without_secrets(v) for v in value if not _is_secret(v)]
    return value


def normalize_entity(raw: dict) -> dict:
    """Single normalization of one /api/states item (shared with the /entities endpoint)."""
    entity_id = raw["entity_id"]
    attributes = raw.get("attributes")
    if not isinstance(attributes, dict):
        attributes = {}
    state = raw.get("state")
    last_changed = raw.get("last_changed")
    friendly_name = attributes.get("friendly_name")
    unit = attributes.get("unit_of_measurement")
    return {
        "entity_id": entity_id,
        "domain": entity_id.split(".", 1)[0],
        "state": state if isinstance(state, str) else "unknown",
        "friendly_name": friendly_name if isinstance(friendly_name, str) else None,
        "unit": unit if isinstance(unit, str) else None,
        "last_changed": last_changed if isinstance(last_changed, str) else "",
        "attributes": _without_secrets(attributes),
    }


def parse_states(raw: list[dict], exclude: list[str]) -> list[EntityState]:
    """Turn the /api/states response into EntityState, skipping malformed items and entity_ids matching an
    `exclude` fnmatch pattern (case-sensitive). Duplicated entity_ids keep the last occurrence."""
    found: dict[str, EntityState] = {}
    for item in raw:
        if not isinstance(item, dict) or not isinstance(item.get("entity_id"), str):
            continue
        n = normalize_entity(item)
        if any(fnmatchcase(n["entity_id"], p) for p in exclude):
            continue
        found[n["entity_id"]] = EntityState(n["entity_id"], n["friendly_name"], n["domain"], n["state"],
                                            n["last_changed"] or None)
    return list(found.values())
