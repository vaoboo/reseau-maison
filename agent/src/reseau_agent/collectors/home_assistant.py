import json
from datetime import datetime

import httpx

from reseau_agent.models import CheckResult


class HaUnreachable(Exception):
    """kind (VAO-12) : "http" (code HTTP), "timeout" (délai dépassé), "unreachable" (injoignable),
    "unreadable" (réponse illisible) ; None quand l'appelant ne le précise pas."""

    def __init__(self, message: str = "", status_code: int | None = None, kind: str | None = None,
                 timeout: float | None = None) -> None:
        super().__init__(message)
        self.status_code = status_code
        self.kind = kind if kind is not None else ("http" if status_code else None)
        self.timeout = timeout

    def reason(self) -> str:
        """Short cause for the logs, without token nor address (never the httpx message)."""
        if self.status_code:
            return f"HTTP {self.status_code}"
        if self.kind == "timeout":
            return f"délai dépassé ({self.timeout:g} s)" if self.timeout else "délai dépassé"
        if self.kind == "unreachable":
            return "injoignable"
        if self.kind == "unreadable":
            return "réponse illisible"
        return "injoignable ou réponse illisible"


# VAO-11 : un seul rendu pour toutes les entités. Chaque ligne : [entity_id, device_id, name_by_user, name].
# Les noms passent par to_json : guillemets et accents restent protégés.
# VAO-12 : chaque ligne est écrite directement (plus de liste recopiée à chaque entité), même réponse.
DEVICES_TEMPLATE = (
    "["
    "{%- for s in states -%}"
    "{%- set d = device_id(s.entity_id) -%}"
    "{{ [s.entity_id, d,"
    " device_attr(d, 'name_by_user') if d else none,"
    " device_attr(d, 'name') if d else none] | to_json }}"
    "{{ ',' if not loop.last else '' }}"
    "{%- endfor -%}"
    "]"
)

DEVICES_TIMEOUT_SECONDS = 5.0  # délai par défaut d'un appel
DEVICES_BACKGROUND_TIMEOUT_SECONDS = 20.0  # VAO-12 : lectures en tâche de fond (premier rendu lent sur le Pi)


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

    async def fetch_devices(self, timeout: float = DEVICES_TIMEOUT_SECONDS) -> dict[str, tuple[str | None, str | None]]:
        """Appareil de chaque entité, par un seul POST /api/template (lecture seule, VAO-11).

        VAO-12 : délai en paramètre ; l'erreur levée dit pourquoi (HaUnreachable.kind)."""
        try:
            response = await self._http.post(
                f"{self._base_url}/api/template",
                headers={"Authorization": f"Bearer {self._token}"},
                json={"template": DEVICES_TEMPLATE},
                timeout=timeout,
            )
            response.raise_for_status()
            return parse_devices(response.text)
        except httpx.HTTPStatusError as exc:
            raise HaUnreachable(str(exc), exc.response.status_code) from exc
        except httpx.TimeoutException as exc:
            raise HaUnreachable(str(exc), kind="timeout", timeout=timeout) from exc
        except httpx.HTTPError as exc:
            raise HaUnreachable(str(exc), kind="unreachable") from exc
        except ValueError as exc:
            raise HaUnreachable(str(exc), kind="unreadable") from exc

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
