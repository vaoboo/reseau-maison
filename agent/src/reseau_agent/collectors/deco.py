"""VAO-61 : API locale du mesh TP-Link Deco, en lecture seule."""
from __future__ import annotations

import base64
import hashlib
import json
import secrets

import httpx
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.PublicKey import RSA
from Crypto.Util.Padding import pad, unpad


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
        if body.get("error_code") == -5002:
            self._clear_session()
            raise DecoUnreadableError("session expirée")
        return body
