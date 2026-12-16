import base64
import json

import httpx
from Crypto.Cipher import AES, PKCS1_v1_5
from Crypto.PublicKey import RSA
from Crypto.Util.Padding import pad, unpad

CHALLENGE = "challenge-value"
ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"


class FakeDeco:
    """Répond comme le firmware S1900 : session externe, RSA puis AES-CBC."""

    def __init__(self, password="secret", clients=None):
        self.password = password
        self.clients = clients or []
        self.key = RSA.generate(1024)
        self.seq = 42
        self.aes_key = None
        self.aes_iv = None
        self.id = None
        self.client_calls = 0
        self.expire_once = False
        self.empty_body = False
        self.non_object_body = False
        self.result_null_once = False

    def _decrypt_rsa(self, hexed: str) -> bytes:
        return PKCS1_v1_5.new(self.key).decrypt(bytes.fromhex(hexed), b"")

    def _encrypt_aes(self, text: str) -> str:
        cipher = AES.new(self.aes_key, AES.MODE_CBC, self.aes_iv)
        return base64.b64encode(cipher.encrypt(pad(text.encode(), 16))).decode()

    def _decrypt_aes(self, blob: str) -> str:
        cipher = AES.new(self.aes_key, AES.MODE_CBC, self.aes_iv)
        return unpad(cipher.decrypt(base64.b64decode(blob)), 16).decode()

    def __call__(self, request: httpx.Request) -> httpx.Response:
        params = request.url.params
        code, body = params.get("code"), request.content.decode()
        if request.url.path == "/" and code == "7" and params.get("asyn") == "1":
            return httpx.Response(401, text=f"00007\r\n00004\r\n00000\r\n{CHALLENGE}\r\n{ALPHABET}\r\n")
        if request.url.path == "/" and code == "16" and body == "enable":
            return httpx.Response(200, text="00000")
        if request.url.path == "/" and code == "16" and body == "get":
            return httpx.Response(200, text=f"00000\r\n{self.key.e:x}\r\n{self.key.n:x}\r\n{self.seq}")
        if request.url.path == "/" and code == "7" and params.get("asyn") == "0":
            self.id = params.get("id")
            if self._decrypt_rsa(body) != self.password.encode():
                return httpx.Response(200, text="00001\r\nlogin failed")
            return httpx.Response(200, text="00000")
        if request.url.path == "/" and code == "16" and params.get("id"):
            kv = self._decrypt_rsa(body[len("set "):]).decode()
            for part in kv.split("&"):
                name, value = part.split("=")
                if name == "k":
                    self.aes_key = value.encode()
                else:
                    self.aes_iv = value.encode()
            return httpx.Response(200, text="00000")
        if request.url.path == "/admin/client" and params.get("form") == "client_list":
            self.client_calls += 1
            fields = dict(p.split("=", 1) for p in body.split("&"))
            sign, data = fields["sign"], fields["data"]
            assert self._decrypt_rsa(sign).decode() == f"k={self.aes_key.decode()}&i={self.aes_iv.decode()}&s={self.seq + len(data)}"
            assert json.loads(self._decrypt_aes(data)) == {"operation": "read", "params": {"device_mac": "default"}}
            if self.expire_once:
                self.expire_once = False
                return httpx.Response(200, text=self._encrypt_aes(json.dumps({"error_code": -5002})))
            if self.empty_body:
                return httpx.Response(200, text="")
            if self.non_object_body:
                return httpx.Response(200, text=self._encrypt_aes(json.dumps([])))
            if self.result_null_once:
                self.result_null_once = False
                return httpx.Response(200, text=self._encrypt_aes(json.dumps({"error_code": 0, "result": None})))
            reply = {"error_code": 0, "result": {"client_list": self.clients}}
            return httpx.Response(200, text=self._encrypt_aes(json.dumps(reply)))
        return httpx.Response(404)
