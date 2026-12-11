import json
from datetime import datetime

import httpx

from reseau_agent.models import CheckResult


class HaUnreachable(Exception):
    def __init__(self, message: str = "", status_code: int | None = None) -> None:
        super().__init__(message)
        self.status_code = status_code


# VAO-11 : un seul rendu pour toutes les entités. Chaque ligne : [entity_id, device_id, name_by_user, name].
# Les noms passent par to_json : guillemets et accents restent protégés.
DEVICES_TEMPLATE = (
    "{%- set ns = namespace(rows=[]) -%}"
    "{%- for s in states -%}"
    "{%- set d = device_id(s.entity_id) -%}"
    "{%- set ns.rows = ns.rows + [[s.entity_id, d,"
    " device_attr(d, 'name_by_user') if d else none,"
    " device_attr(d, 'name') if d else none]] -%}"
    "{%- endfor -%}"
    "{{ ns.rows | to_json }}"
)

DEVICES_TIMEOUT_SECONDS = 5.0


def _text(value) -> str | None:
    return value.strip() if isinstance(value, str) and value.strip() else None


def parse_devices(text: str) -> dict[str, tuple[str | None, str | None]]:
    """Read the DEVICES_TEMPLATE answer: {entity_id: (device_id, device_name)}, name_by_user first.

    Raises ValueError if the answer is not a JSON list; malformed rows are skipped."""
    rows = json.loads(text)
    if not isinstance(rows, list):
        raise ValueError("réponse inattendue : liste attendue")
    found: dict[str, tuple[str | None, str | None]] = {}
    for row in rows:
        if not isinstance(row, list) or len(row) != 4 or not isinstance(row[0], str):
            continue
        entity_id, device_id, name_by_user, name = row
        device_id = _text(device_id)
        found[entity_id] = (device_id, (_text(name_by_user) or _text(name)) if device_id else None)
    return found


class HomeAssistantClient:
    def __init__(self, base_url: str, token: str, http: httpx.AsyncClient) -> None:
        self._base_url = base_url.rstrip("/")
        self._token = token
        self._http = http
        self.last_states: list[dict] | None = None

    async def fetch_states(self) -> list[dict]:
        try:
            response = await self._http.get(
                f"{self._base_url}/api/states",
                headers={"Authorization": f"Bearer {self._token}"},
            )
            response.raise_for_status()
            states = response.json()
        except httpx.HTTPStatusError as exc:
            raise HaUnreachable(str(exc), exc.response.status_code) from exc
        except (httpx.HTTPError, ValueError) as exc:
            raise HaUnreachable(str(exc)) from exc
        if not isinstance(states, list):
            raise HaUnreachable("réponse inattendue : liste attendue")
        return states

    async def fetch_devices(self) -> dict[str, tuple[str | None, str | None]]:
        """Appareil de chaque entité, par un seul POST /api/template (lecture seule, VAO-11)."""
        try:
            response = await self._http.post(
                f"{self._base_url}/api/template",
                headers={"Authorization": f"Bearer {self._token}"},
                json={"template": DEVICES_TEMPLATE},
                timeout=DEVICES_TIMEOUT_SECONDS,
            )
            response.raise_for_status()
            return parse_devices(response.text)
        except httpx.HTTPStatusError as exc:
            raise HaUnreachable(str(exc), exc.response.status_code) from exc
        except (httpx.HTTPError, ValueError) as exc:
            raise HaUnreachable(str(exc)) from exc

    async def check(self, now: datetime) -> CheckResult:
        try:
            states = await self.fetch_states()
        except HaUnreachable as exc:
            self.last_states = None
            if exc.status_code in (401, 403):
                detail = f"jeton refusé ({exc.status_code})"
            else:
                detail = "injoignable"
            return CheckResult("home_assistant", False, detail, {}, now)
        self.last_states = states
        return CheckResult("home_assistant", True, None, {"entities": len(states)}, now)
