import json
import logging
from datetime import datetime

import httpx

from reseau_agent.collectors.mac import normalize_mac, normalize_name
from reseau_agent.models import CheckResult, NetworkDevice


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


log = logging.getLogger("reseau_agent.collectors.home_assistant")


def _template_error_detail(response: httpx.Response) -> str:
    """Message d'erreur de template pour les logs : ni URL ni jeton."""
    text = response.text.strip()
    try:
        message = json.loads(text).get("message")
        if isinstance(message, str) and message.strip():
            text = message.strip()
    except (ValueError, AttributeError):
        pass
    return " ".join(text.split())[:300]


# VAO-11 : un seul rendu pour toutes les entités. Chaque ligne : [entity_id, device_id, name_by_user, name].
# Les noms passent par to_json : guillemets et accents restent protégés.
# VAO-12 : chaque ligne est écrite directement (plus de liste recopiée à chaque entité), même réponse.
DEVICES_TEMPLATE = (
    "["
    "{%- for s in states -%}"
    "{%- set d = device_id(s.entity_id) -%}"
    "{{ [s.entity_id, d,"
    " device_attr(d, 'name_by_user') if d else none,"
    " device_attr(d, 'name') if d else none,"
    " device_attr(d, 'manufacturer') if d else none,"
    " (device_attr(d, 'connections') | list) if d else none] | to_json }}"
    "{{ ',' if not loop.last else '' }}"
    "{%- endfor -%}"
    "]"
)

DEVICES_TIMEOUT_SECONDS = 5.0  # délai par défaut d'un appel
DEVICES_BACKGROUND_TIMEOUT_SECONDS = 20.0  # VAO-12 : lectures en tâche de fond (premier rendu lent sur le Pi)


def _text(value) -> str | None:
    return value.strip() if isinstance(value, str) and value.strip() else None


def _macs(value) -> tuple[str, ...]:
    """Extrait les MAC des `connections` Home Assistant, sous forme normalisée et triée."""
    if not isinstance(value, (list, tuple)):
        return ()
    found = set()
    for item in value:
        if isinstance(item, (list, tuple)) and len(item) >= 2:
            if str(item[0]).lower() != "mac":
                continue
            item = item[1]
        mac = normalize_mac(item)
        if mac is not None:
            found.add(mac)
    return tuple(sorted(found))


def parse_devices(text: str) -> dict[str, tuple[str | None, str | None]]:
    """Read the DEVICES_TEMPLATE answer: {entity_id: (device_id, device_name)}, name_by_user first.

    Raises ValueError if the answer is not a JSON list; malformed rows are skipped."""
    return {eid: (did, name) for eid, (did, name, _mfr, _macs) in parse_device_rows(text).items()}


def parse_device_rows(text: str) -> dict[str, tuple[str | None, str | None, str | None, tuple[str, ...]]]:
    """Read the DEVICES_TEMPLATE answer: {entity_id: (device_id, name, manufacturer, macs)}.

    Accepts legacy 4/5-field rows and V3.6 6-field rows. Malformed rows are skipped."""
    rows = json.loads(text)
    if not isinstance(rows, list):
        raise ValueError("réponse inattendue : liste attendue")
    found: dict[str, tuple[str | None, str | None, str | None, tuple[str, ...]]] = {}
    for row in rows:
        if not isinstance(row, list) or len(row) not in (4, 5, 6) or not isinstance(row[0], str):
            continue
        entity_id = row[0]
        device_id = _text(row[1])
        name_by_user = row[2] if len(row) > 2 else None
        name = row[3] if len(row) > 3 else None
        manufacturer = row[4] if len(row) > 4 else None
        connections = row[5] if len(row) > 5 else None
        found[entity_id] = (
            device_id,
            (_text(name_by_user) or _text(name)) if device_id else None,
            _text(manufacturer) if device_id else None,
            _macs(connections) if device_id else (),
        )
    return found


def match_network_devices(device_rows: dict, network_devices: list[NetworkDevice]) -> dict[str, str]:
    """VAO-51 : rapprochement par MAC, puis par nom normalisé ; {mac: ha_device_id}."""
    by_mac: dict[str, str] = {}
    by_name: dict[str, str] = {}
    for info in device_rows.values():
        if not isinstance(info, (tuple, list)) or len(info) < 2:
            continue
        did = _text(info[0])
        if did is None:
            continue
        if len(info) > 3 and isinstance(info[3], (tuple, list)):
            for mac in info[3]:
                by_mac.setdefault(mac, did)
        name = normalize_name(_text(info[1]))
        if name is not None:
            by_name.setdefault(name, did)
    matched: dict[str, str] = {}
    for device in network_devices:
        did = by_mac.get(device.mac)
        if did is None and device.hostname is not None:
            did = by_name.get(normalize_name(device.hostname))
        if did is not None:
            matched[device.mac] = did
    return matched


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

    async def _fetch_device_rows(
        self, timeout: float
    ) -> dict[str, tuple[str | None, str | None, str | None, tuple[str, ...]]]:
        """Une seule lecture /api/template, avec fabricant pour V3.6 (VAO-50/52)."""
        try:
            response = await self._http.post(
                f"{self._base_url}/api/template",
                headers={"Authorization": f"Bearer {self._token}"},
                json={"template": DEVICES_TEMPLATE},
                timeout=timeout,
            )
            response.raise_for_status()
            return parse_device_rows(response.text)
        except httpx.HTTPStatusError as exc:
            log.warning(
                "template appareils HTTP %s : %s",
                exc.response.status_code,
                _template_error_detail(exc.response),
            )
            raise HaUnreachable(str(exc), exc.response.status_code) from exc
        except httpx.TimeoutException as exc:
            raise HaUnreachable(str(exc), kind="timeout", timeout=timeout) from exc
        except httpx.HTTPError as exc:
            raise HaUnreachable(str(exc), kind="unreachable") from exc
        except ValueError as exc:
            raise HaUnreachable(str(exc), kind="unreadable") from exc

    async def fetch_devices(self, timeout: float = DEVICES_TIMEOUT_SECONDS) -> dict[str, tuple[str | None, str | None]]:
        """Appareil de chaque entité, par un seul POST /api/template (lecture seule, VAO-11).

        VAO-12 : délai en paramètre ; l'erreur levée dit pourquoi (HaUnreachable.kind)."""
        rows = await self._fetch_device_rows(timeout)
        return {eid: (did, name) for eid, (did, name, _mfr, _macs) in rows.items()}

    async def fetch_device_details(
        self, timeout: float = DEVICES_TIMEOUT_SECONDS
    ) -> dict[str, tuple[str | None, str | None, str | None, tuple[str, ...]]]:
        """V3.6 : même lecture, mais garde fabricant, nom et MAC de l'appareil."""
        return await self._fetch_device_rows(timeout)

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
