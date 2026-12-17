import asyncio
import hashlib
import hmac
from datetime import datetime
from typing import Any

import httpx

from reseau_agent.collectors.mac import ipv4, normalize_mac, vendor_prefix
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot, SpeedSample

LAN_PATH = "lan/browser/pub/"
DHCP_PATH = "dhcp/dynamic_lease/"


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


class _RightsDenied(_FreeboxError):
    pass


class _UnreadableNetwork(_FreeboxError):
    pass


class _UnreachableNetwork(_FreeboxError):
    pass


def _text(value: Any) -> str | None:
    if isinstance(value, str) and value.strip():
        return value.strip()
    return None


def _link(value: Any) -> str:
    raw = _text(value)
    if raw is None:
        return "wired"
    lowered = raw.lower()
    return "wifi" if "wifi" in lowered or "wireless" in lowered or "wlan" in lowered else "wired"


def _merge_network_rows(lan: list[dict], leases: list[dict], now: datetime) -> list[NetworkDevice]:
    """Fusion par MAC normalisée ; le nom LAN est prioritaire, le bail DHCP le complète.

    VAO-90 : l'IPv4 (jamais IPv6) est conservée ; le bail DHCP prime sur l'adresse LAN.
    """
    found: dict[str, NetworkDevice] = {}
    for row in lan:
        mac = normalize_mac(row.get("mac"))
        if mac is None:
            continue
        active = row.get("active")
        online = active if isinstance(active, bool) else True
        found[mac] = NetworkDevice(
            mac=mac,
            hostname=_text(row.get("hostname")),
            vendor=_text(row.get("vendor_name")) or _text(row.get("vendor")) or vendor_prefix(mac),
            link=_link(row.get("link") or row.get("media") or row.get("type")),
            online=online,
            seen_at=now,
            ip=ipv4(row.get("primary_addr") or row.get("ip")),
        )
    for row in leases:
        mac = normalize_mac(row.get("mac"))
        if mac is None:
            continue
        previous = found.get(mac)
        hostname = _text(row.get("hostname")) or _text(row.get("comment"))
        vendor = _text(row.get("vendor_name")) or _text(row.get("vendor"))
        lease_ip = ipv4(row.get("ip"))
        if previous is None:
            found[mac] = NetworkDevice(
                mac=mac, hostname=hostname, vendor=vendor or vendor_prefix(mac),
                link="wired", online=True, seen_at=now, ip=lease_ip,
            )
        else:
            found[mac] = NetworkDevice(
                mac=mac,
                hostname=previous.hostname or hostname,
                vendor=previous.vendor or vendor or vendor_prefix(mac),
                link=previous.link,
                online=previous.online or True,
                seen_at=now,
                ip=lease_ip or previous.ip,
            )
    return [found[mac] for mac in sorted(found)]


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

    async def _read_network_list(self, path: str) -> list[dict]:
        """Une lecture authentifiée ; distingue droits insuffisants et session expirée."""
        base = await self._discover()
        try:
            r = await self._http.get(
                f"{base}{path}", headers={"X-Fbx-App-Auth": self._session_token or ""}
            )
        except httpx.HTTPError as exc:
            raise _UnreachableNetwork() from exc
        try:
            body = r.json()
        except ValueError as exc:
            raise _UnreadableNetwork() from exc
        error_code = body.get("error_code") if isinstance(body, dict) else None
        if error_code == "auth_required":
            raise _AuthRequired()
        if r.status_code == 403:
            raise _RightsDenied()
        try:
            r.raise_for_status()
        except httpx.HTTPError as exc:
            raise _UnreachableNetwork() from exc
        if not isinstance(body, dict) or not body.get("success"):
            raise _UnreadableNetwork()
        result = body.get("result")
        if not isinstance(result, list):
            raise _UnreadableNetwork()
        return [row for row in result if isinstance(row, dict)]

    async def fetch_network(self, now: datetime) -> NetworkSnapshot:
        """VAO-51 : LAN + baux DHCP, jamais d'adresse IP, clean state sur 403."""
        try:
            if self._session_token is None:
                await self._login()
            try:
                lan, leases = await asyncio.gather(
                    self._read_network_list(LAN_PATH), self._read_network_list(DHCP_PATH)
                )
            except _AuthRequired:
                await self._login()
                lan, leases = await asyncio.gather(
                    self._read_network_list(LAN_PATH), self._read_network_list(DHCP_PATH)
                )
            return NetworkSnapshot(_merge_network_rows(lan, leases, now), now, True, None)
        except _RightsDenied:
            # Le jeton est valide : on garde la session, mais on ne retentera pas à chaque cycle.
            return NetworkSnapshot([], now, False, "droits Réseau/DHCP insuffisants")
        except _UnreadableNetwork:
            return NetworkSnapshot([], now, False, "réponse réseau illisible")
        except (httpx.HTTPError, _FreeboxError, ValueError, KeyError, TypeError):
            self._session_token = None
            return NetworkSnapshot([], now, False, "box injoignable")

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
