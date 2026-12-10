"""Envoi de notifications ntfy.

Les valeurs d'en-tête HTTP doivent tenir en latin-1 : le titre est encodé en
RFC 2047 (convention ntfy, "=?UTF-8?B?...?=") dès qu'il contient autre chose
que de l'ASCII, ce qui préserve les accents sans risque de plantage.
"""
from __future__ import annotations

import base64

import httpx


def _header_safe(title: str) -> str:
    if title.isascii():
        return title
    return "=?UTF-8?B?" + base64.b64encode(title.encode("utf-8")).decode("ascii") + "?="


class NtfyNotifier:
    def __init__(self, server_url: str, topic: str, http: httpx.AsyncClient) -> None:
        self._url = f"{server_url.rstrip('/')}/{topic}"
        self._http = http

    async def send(self, title: str, message: str) -> bool:
        try:
            resp = await self._http.post(
                self._url,
                content=message.encode("utf-8"),
                headers={"Title": _header_safe(title)},
            )
        except httpx.HTTPError:
            return False
        return resp.is_success
