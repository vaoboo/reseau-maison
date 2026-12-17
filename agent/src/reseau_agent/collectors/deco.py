"""VAO-61 : API locale du mesh TP-Link Deco, en lecture seule."""
from __future__ import annotations

import base64
import hashlib
import json
import secrets
from datetime import datetime

import httpx
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.PublicKey import RSA
from Crypto.Util.Padding import pad, unpad

from reseau_agent.collectors.mac import ipv4, normalize_mac, vendor_prefix
from reseau_agent.models import NetworkDevice, NetworkSnapshot


def security_encode(left: str, right: str, alphabet: str) -> str:
    """Le défi du Deco : XOR caractère à caractère, replié sur son alphabet (187 au-delà)."""
    encoded = []
    for index in range(max(len(left), len(right))):
        left_code = ord(left[index]) if index < len(left) else 187
        right_code = ord(right[index]) if index < len(right) else 187
        encoded.append(alphabet[(left_code ^ right_code) % len(alphabet)])
    return "".join(encoded)


def rsa_encrypt(n: int, e: int, plaintext: bytes) -> str:
    """PKCS#1 v1.5 par blocs (taille du module - 11 octets), hexadécimal concaténé."""
    encryptor = PKCS1_v1_5.new(RSA.construct((n, e)))
    block_size = (n.bit_length() + 7) // 8
    per_block = block_size - 11
    return "".join(
        encryptor.encrypt(plaintext[i:i + per_block]).hex()
        for i in range(0, len(plaintext), per_block)
    )


def aes_encrypt(key: bytes, iv: bytes, plaintext: bytes) -> bytes:
    return AES.new(key, AES.MODE_CBC, iv).encrypt(pad(plaintext, AES.block_size))


def aes_decrypt(key: bytes, iv: bytes, ciphertext: bytes) -> bytes:
    return unpad(AES.new(key, AES.MODE_CBC, iv).decrypt(ciphertext), AES.block_size)


class DecoAuthError(Exception):
    """Mot de passe refusé par le Deco."""


class DecoUnreadableError(Exception):
    """Réponse absente, illisible ou padding invalide."""


AUTH_ERROR = "Deco : mot de passe refusé"
UNREACHABLE_ERROR = "Deco injoignable"
UNREADABLE_ERROR = "Deco : réponse illisible"


def _decode_name(value: object) -> str | None:
    if not isinstance(value, str) or not value.strip():
        return None
    try:
        return base64.b64decode(value, validate=True).decode("utf-8").strip() or None
    except ValueError:
        return value.strip()


def _clients(rows: list, now: datetime) -> list[NetworkDevice]:
    found: dict[str, NetworkDevice] = {}
    for row in rows:
        if not isinstance(row, dict):
            continue
        mac = normalize_mac(row.get("mac"))
        if mac is None:
            continue
        connection = row.get("connection_type")
        link = "wifi" if isinstance(connection, str) and "band" in connection.lower() else "wired"
        online = row.get("online")
        found[mac] = NetworkDevice(
            mac=mac, hostname=_decode_name(row.get("name")), vendor=vendor_prefix(mac),
            link=link, online=online if isinstance(online, bool) else True, seen_at=now,
            ip=ipv4(row.get("ip")),
        )
    return [found[mac] for mac in sorted(found)]


_MIN_AES_KEY = 10 ** 15
_MAX_AES_KEY = 10 ** 16


class DecoCollector:
    def __init__(self, host: str, password: str, http: httpx.AsyncClient) -> None:
        self._origin = host.rstrip("/") if host.startswith("http") else f"http://{host.strip('/')}"
        self._password = password
        self._http = http
        self._id: str | None = None
        self._aes_key: str | None = None
        self._aes_iv: str | None = None
        self._rsa_n: int | None = None
        self._rsa_e: int | None = None
        self._seq: int | None = None

    def _aes_key_bytes(self) -> bytes:
        return self._aes_key.encode()

    def _aes_iv_bytes(self) -> bytes:
        return self._aes_iv.encode()

    def _clear_session(self) -> None:
        self._id = None

    async def _post(self, params: dict, data: str) -> httpx.Response:
        return await self._http.post(f"{self._origin}/", params=params, data=data)

    async def _login(self) -> None:
        challenge = (await self._post({"code": 7, "asyn": 1}, "")).text.rstrip("\r\n").splitlines()
        if len(challenge) < 5:
            raise DecoUnreadableError("défi Deco incomplet")
        await self._post({"code": 16, "asyn": 0}, "enable")
        keys = (await self._post({"code": 16, "asyn": 0}, "get")).text.rstrip("\r\n").splitlines()
        if len(keys) < 4 or keys[0] != "00000":
            raise DecoUnreadableError("clés Deco illisibles")
        self._rsa_e, self._rsa_n, self._seq = int(keys[1], 16), int(keys[2], 16), int(keys[3])
        self._aes_key = str(secrets.randbelow(_MAX_AES_KEY - _MIN_AES_KEY) + _MIN_AES_KEY)
        self._aes_iv = str(secrets.randbelow(_MAX_AES_KEY - _MIN_AES_KEY) + _MIN_AES_KEY)
        password_md5 = hashlib.md5(self._password.encode()).hexdigest()
        self._id = security_encode(challenge[3], password_md5, challenge[4])
        encrypted = rsa_encrypt(self._rsa_n, self._rsa_e, self._password.encode())
        if not (await self._post({"code": 7, "asyn": 0, "id": self._id}, encrypted)).text.startswith("00000"):
            self._clear_session()
            raise DecoAuthError("mot de passe refusé")
        key_string = f"k={self._aes_key}&i={self._aes_iv}"
        installed = rsa_encrypt(self._rsa_n, self._rsa_e, key_string.encode())
        if not (await self._post({"code": 16, "asyn": 0, "id": self._id}, f"set {installed}")).text.startswith("00000"):
            raise DecoUnreadableError("clé AES refusée")

    async def _request(self, path: str, form: str, operation: dict) -> dict:
        payload = json.dumps(operation, separators=(",", ":"))
        data = base64.b64encode(aes_encrypt(self._aes_key_bytes(), self._aes_iv_bytes(), payload.encode())).decode()
        sign_text = f"k={self._aes_key}&i={self._aes_iv}&s={self._seq + len(data)}"
        sign = rsa_encrypt(self._rsa_n, self._rsa_e, sign_text.encode())
        response = await self._http.post(
            f"{self._origin}/{path}", params={"form": form, "id": self._id},
            data=f"sign={sign}&data={data}",
        )
        if response.status_code in (401, 403):
            self._clear_session()
            raise DecoUnreadableError("session refusée")
        response.raise_for_status()
        if not response.text:
            self._clear_session()
            raise DecoUnreadableError("réponse vide")
        try:
            body = json.loads(aes_decrypt(self._aes_key_bytes(), self._aes_iv_bytes(), base64.b64decode(response.text)))
        except (ValueError, IndexError) as err:
            self._clear_session()
            raise DecoUnreadableError("réponse illisible") from err
        if not isinstance(body, dict):
            self._clear_session()
            raise DecoUnreadableError("réponse illisible")
        if body.get("error_code") == -5002:
            self._clear_session()
            raise DecoUnreadableError("session expirée")
        return body

    async def fetch_network(self, now: datetime) -> NetworkSnapshot:
        try:
            if self._id is None:
                await self._login()
            try:
                answer = await self._request(
                    "admin/client", "client_list", {"operation": "read", "params": {"device_mac": "default"}}
                )
            except DecoUnreadableError:
                await self._login()
                answer = await self._request(
                    "admin/client", "client_list", {"operation": "read", "params": {"device_mac": "default"}}
                )
            result = answer.get("result")
            if not isinstance(result, dict):
                raise DecoUnreadableError("result absent")
            clients = result.get("client_list")
            if not isinstance(clients, list):
                raise DecoUnreadableError("client_list absent")
            return NetworkSnapshot(_clients(clients, now), now, True, None)
        except DecoAuthError:
            return NetworkSnapshot([], now, False, AUTH_ERROR)
        except DecoUnreadableError:
            self._clear_session()
            return NetworkSnapshot([], now, False, UNREADABLE_ERROR)
        except (httpx.HTTPError, httpx.InvalidURL, ValueError, KeyError, TypeError):
            self._clear_session()
            return NetworkSnapshot([], now, False, UNREACHABLE_ERROR)
