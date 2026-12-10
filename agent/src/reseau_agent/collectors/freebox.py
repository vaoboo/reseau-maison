import hashlib
import hmac
from datetime import datetime

import httpx

from reseau_agent.models import CheckResult, SpeedSample


def _is_number(value: object) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool)


def speed_from_result(result: CheckResult) -> SpeedSample | None:
    if not result.ok:
        return None
    down = result.metrics.get("down_mbps")
    up = result.metrics.get("up_mbps")
    if down is None or up is None:
        return None
    return SpeedSample(
        sampled_at=result.checked_at,
        rate_down_mbps=down,
        rate_up_mbps=up,
        line_down_mbps=result.metrics.get("line_down_mbps"),
        line_up_mbps=result.metrics.get("line_up_mbps"),
    )


class _FreeboxError(Exception):
    pass


class _AuthRequired(_FreeboxError):
    pass


class FreeboxCollector:
    def __init__(self, host: str, app_id: str, app_token: str, http: httpx.AsyncClient) -> None:
        self._origin = f"http://{host}"
        self._app_id = app_id
        self._app_token = app_token
        self._http = http
        self._api_base: str | None = None
        self._session_token: str | None = None

    async def _discover(self) -> str:
        if self._api_base is None:
            r = await self._http.get(f"{self._origin}/api_version")
            r.raise_for_status()
            info = r.json()
            major = str(info["api_version"]).split(".")[0]
            self._api_base = f"{self._origin}{info['api_base_url']}v{major}/"
        return self._api_base

    async def _login(self) -> None:
        base = await self._discover()
        r = await self._http.get(f"{base}login/")
        r.raise_for_status()
        challenge = r.json()["result"]["challenge"]
        password = hmac.new(
            self._app_token.encode(), challenge.encode(), hashlib.sha1
        ).hexdigest()
        r = await self._http.post(
            f"{base}login/session/", json={"app_id": self._app_id, "password": password}
        )
        body = r.json()
        if not body.get("success"):
            raise _FreeboxError("login refusé")
        self._session_token = body["result"]["session_token"]

    async def _read_connection(self) -> dict:
        base = await self._discover()
        r = await self._http.get(
            f"{base}connection/", headers={"X-Fbx-App-Auth": self._session_token or ""}
        )
        try:
            body = r.json()
        except ValueError as exc:
            raise _FreeboxError("réponse invalide") from exc
        if not body.get("success"):
            if body.get("error_code") == "auth_required":
                raise _AuthRequired()
            raise _FreeboxError(str(body.get("error_code")))
        return body["result"]

    async def check(self, now: datetime) -> CheckResult:
        try:
            if self._session_token is None:
                await self._login()
            try:
                result = await self._read_connection()
            except _AuthRequired:
                await self._login()
                result = await self._read_connection()
            metrics = {
                "down_mbps": result["rate_down"] * 8 / 1e6,
                "up_mbps": result["rate_up"] * 8 / 1e6,
            }
            # Débit de la ligne (bits/s) : absent ou invalide => clé omise, sans panne.
            for field, key in (("bandwidth_down", "line_down_mbps"), ("bandwidth_up", "line_up_mbps")):
                raw = result.get(field)
                if _is_number(raw):
                    metrics[key] = raw / 1e6
        except (httpx.HTTPError, _FreeboxError, KeyError, ValueError, TypeError):
            self._session_token = None
            return CheckResult("freebox", False, "injoignable", {}, now)
        return CheckResult("freebox", True, None, metrics, now)
