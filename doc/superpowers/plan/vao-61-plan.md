# Plan d'exécution - VAO-61 : source Deco dans l'inventaire réseau

> **Pour les agents exécutants :** sous-skill obligatoire : `superpowers:subagent-driven-development` (recommandé) ou `superpowers:executing-plans` pour dérouler ce plan tâche par tâche. Les étapes sont des cases à cocher (`- [ ]`).

**But :** alimenter l'inventaire réseau de l'agent avec les appareils connectés du mesh TP-Link Deco (S1900), fusionnés par MAC avec ceux de la Freebox, sans jamais exposer d'adresse IP.

**Architecture :** un collecteur `DecoCollector` dans l'agent parle à l'API locale du Deco principal (session héritée « outer session » : défi, mot de passe chiffré RSA, session AES-CBC). Chaque source produit un `NetworkSnapshot` ; une fonction pure les fusionne par MAC avant l'enregistrement SQLite existant. La source est optionnelle et configurée dans `config.toml`.

**Pile technique :** Python 3.12, `httpx` (déjà présent), `asyncio`, `pycryptodome` (nouvelle dépendance, AES/RSA), SQLite existant.

**Spec :** `doc/superpowers/specs/2026-12-15-reseau-sources-multiples-deco-design.md`

## Contraintes globales

- Aucune adresse IP stockée, journalisée ou renvoyée : ni en base, ni dans les logs, ni dans `/network`, ni dans un ticket ou un commit.
- Le mot de passe Deco ne doit jamais apparaître dans les logs, un ticket ou un commit ; il vit dans `config.toml` (ignoré par git).
- Lecture seule sur le Deco : aucune écriture, aucun blocage, aucun redémarrage.
- Une seule nouvelle dépendance : `pycryptodome`. Aucun changement de schéma (`user_version` reste 4), aucune modification de l'app Android.
- Une seule session admin Deco à la fois : pas de reconnexions en rafale, backoff de 1 h après un refus d'authentification.
- TDD strict : un **nouveau** fichier de test par tâche ; les fichiers de test déjà suivis par git ne se modifient pas.
- Windows/PowerShell, Python 3.12 ; toutes les commandes se lancent depuis `agent/`.

## Points de vigilance

1. **Mot de passe avec accents, espaces ou symboles** : le même encodage UTF-8 doit servir au RSA et au MD5 du défi ; un mot de passe mal encodé échoue silencieusement. Testé dans la tâche 3.
2. **Nom d'appareil envoyé en base64 par le firmware** (ou nom qui ressemble à du base64 sans en être) : le décodage doit retomber proprement sur le nom brut. Testé dans la tâche 4.
3. **Réponse 200 vide ou au padding invalide après un redémarrage du Deco** (session périmée) : doit être traitée comme illisible, session vidée, sans planter le cycle. Testé dans la tâche 4.
4. **Même appareil vu par plusieurs sources avec des informations contradictoires** (nom, filaire/Wi-Fi, en ligne) : une seule ligne, règles de priorité fixes. Testé dans la tâche 5.
5. **Deco lent, muet ou qui plante pendant un cycle** : timeout borné et Déco isolé ; la Freebox doit continuer. Testé dans les tâches 4 et 6.

---

### Task 1 : Configuration optionnelle de la source Deco

**Fichiers :**
- Modifier : `agent/src/reseau_agent/config.py`
- Modifier : `agent/config.example.toml`
- Test : `agent/tests/test_config_deco.py`

**Interfaces :**
- Consomme : `load_config(path: str | Path) -> Config` (existant).
- Produit : `Config.deco_host: str = ""` et `Config.deco_password: str = ""` ; la source est active quand les deux sont remplis, éteinte sinon.

- [ ] **Étape 1 : écrire le test qui échoue**

```python
# agent/tests/test_config_deco.py
import pytest
from reseau_agent.config import load_config

BASE = """
bind_host = "127.0.0.1"
port = 8765
api_token = "tok"
ha_url = "http://ha:8123"
ha_token = "hat"
tapo_entities = ["switch.a"]
freebox_host = "box"
freebox_app_id = "id"
freebox_app_token = "ft"
ntfy_topic = "topic"
"""

def write(tmp_path, text):
    p = tmp_path / "config.toml"
    p.write_text(text, encoding="utf-8")
    return p

def test_deco_is_disabled_by_default(tmp_path):
    cfg = load_config(write(tmp_path, BASE))
    assert (cfg.deco_host, cfg.deco_password) == ("", "")

def test_deco_source_is_read_when_both_values_are_set(tmp_path):
    cfg = load_config(write(tmp_path, BASE + 'deco_host = "http://deco"\ndeco_password = "pw"\n'))
    assert (cfg.deco_host, cfg.deco_password) == ("http://deco", "pw")

@pytest.mark.parametrize("extra", ['deco_host = "http://deco"\n', 'deco_password = "pw"\n'])
def test_deco_refuses_half_a_configuration(tmp_path, extra):
    with pytest.raises(ValueError, match="deco"):
        load_config(write(tmp_path, BASE + extra))

def test_deco_rejects_wrong_types(tmp_path):
    with pytest.raises(ValueError):
        load_config(write(tmp_path, BASE + 'deco_host = 3\ndeco_password = "pw"\n'))
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_config_deco.py -v`
Attendu : ÉCHEC (`AttributeError: 'Config' object has no attribute 'deco_host'`, ou `TypeError` sur `Config(**data)`).

- [ ] **Étape 3 : implémenter dans `agent/src/reseau_agent/config.py`**

Ajouter à la fin de `Config` (après `timezone`) :

```python
    deco_host: str = ""
    deco_password: str = ""
```

Ajouter `"deco_host", "deco_password"` à `_STR_FIELDS`, et dans `_validate_types` :

```python
    if bool(cfg.deco_host) != bool(cfg.deco_password):
        raise ValueError(f"{path}: 'deco_host' et 'deco_password' doivent être remplis ensemble")
```

Ajouter dans `agent/config.example.toml`, après le bloc Freebox :

```toml
# Optionnel : source TP-Link Deco (mesh). Les deux valeurs vides = source éteinte.
deco_host = "http://192.168.1.1"                 # unité principale du mesh
deco_password = "REMPLACER_PAR_LE_MOT_DE_PASSE"  # jamais commité
```

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_config_deco.py -v`
Attendu : SUCCÈS (5 cas, dont 2 paramétrés).

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/config.py agent/config.example.toml agent/tests/test_config_deco.py
git commit -m "VAO-61 : configuration optionnelle de la source Deco"
```

---

### Task 2 : Chiffrement de la session Deco (défi, RSA, AES)

**Fichiers :**
- Modifier : `agent/pyproject.toml`
- Créer : `agent/src/reseau_agent/collectors/deco.py`
- Test : `agent/tests/test_deco_crypto.py`

**Interfaces :**
- Produit :
  - `security_encode(left: str, right: str, alphabet: str) -> str`
  - `rsa_encrypt(n: int, e: int, plaintext: bytes) -> str` (hexadécimal, blocs PKCS#1 v1.5 concaténés)
  - `aes_encrypt(key: bytes, iv: bytes, plaintext: bytes) -> bytes`
  - `aes_decrypt(key: bytes, iv: bytes, ciphertext: bytes) -> bytes`

- [ ] **Étape 1 : écrire le test qui échoue**

```python
# agent/tests/test_deco_crypto.py
from Crypto.Cipher import PKCS1_v1_5
from Crypto.PublicKey import RSA

from reseau_agent.collectors.deco import aes_decrypt, aes_encrypt, rsa_encrypt, security_encode

ALPHABET = "abcdefghij"
KEY = RSA.generate(1024)

def test_security_encode_xors_chars_into_the_alphabet():
    assert security_encode("ab", "cd", ALPHABET) == "cg"

def test_security_encode_pads_the_shorter_side_with_187():
    assert security_encode("a", "ab", ALPHABET) == "ah"

def test_rsa_encrypt_roundtrips_through_pkcs1_v1_5():
    encrypted = bytes.fromhex(rsa_encrypt(KEY.n, KEY.e, b"secret"))
    assert PKCS1_v1_5.new(KEY).decrypt(encrypted, b"") == b"secret"

def test_rsa_encrypt_splits_a_long_plaintext_in_blocks():
    encrypted = bytes.fromhex(rsa_encrypt(KEY.n, KEY.e, b"x" * 200))
    assert len(encrypted) == 2 * ((KEY.n.bit_length() + 7) // 8)

def test_aes_roundtrip_with_pkcs7_padding():
    key, iv = b"1234567890123456", b"6543210987654321"
    ciphertext = aes_encrypt(key, iv, b'{"a":1}')
    assert len(ciphertext) % 16 == 0
    assert aes_decrypt(key, iv, ciphertext) == b'{"a":1}'
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_deco_crypto.py -v`
Attendu : ÉCHEC (`ModuleNotFoundError: No module named 'reseau_agent.collectors.deco'`).

- [ ] **Étape 3 : ajouter la dépendance et implémenter**

Dans `agent/pyproject.toml`, dépendances du projet : ajouter `"pycryptodome>=3.20"`. Puis `pip install -e ".[dev]"`.

Dans `agent/src/reseau_agent/collectors/deco.py` :

```python
"""VAO-61 : API locale du mesh TP-Link Deco, en lecture seule."""
from __future__ import annotations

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
```

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_deco_crypto.py -v`
Attendu : SUCCÈS (5 tests).

- [ ] **Étape 5 : commit**

```powershell
git add agent/pyproject.toml agent/src/reseau_agent/collectors/deco.py agent/tests/test_deco_crypto.py
git commit -m "VAO-61 : chiffrement de la session Deco (défi, RSA, AES)"
```

---

### Task 3 : Session Deco (connexion et requête chiffrée)

**Fichiers :**
- Modifier : `agent/src/reseau_agent/collectors/deco.py`
- Créer : `agent/tests/fake_deco.py` (faux routeur partagé, sans réseau)
- Test : `agent/tests/test_deco_login.py`

**Interfaces :**
- Consomme : les helpers de la tâche 2.
- Produit :
  - `class DecoAuthError(Exception)` et `class DecoUnreadableError(Exception)`
  - `class DecoCollector:`
    - `def __init__(self, host: str, password: str, http: httpx.AsyncClient) -> None` (`host` accepte avec ou sans `http://`)
    - `async def _login(self) -> None`
    - `async def _request(self, path: str, form: str, operation: dict) -> dict`

- [ ] **Étape 1 : écrire le faux routeur puis le test qui échoue**

```python
# agent/tests/fake_deco.py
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
            assert json.loads(self._decrypt_aes(data)) == {"operation": "read"}
            reply = {"error_code": 0, "result": {"client_list": self.clients}}
            return httpx.Response(200, text=self._encrypt_aes(json.dumps(reply)))
        return httpx.Response(404)
```

```python
# agent/tests/test_deco_login.py
import logging

import httpx
import pytest

from reseau_agent.collectors.deco import DecoAuthError, DecoCollector
from fake_deco import FakeDeco

def _client(fake):
    return httpx.AsyncClient(transport=httpx.MockTransport(fake))

async def test_login_sends_the_password_and_installs_the_aes_key():
    fake = FakeDeco()
    async with _client(fake) as http:
        await DecoCollector("http://deco", "secret", http)._login()
    assert fake.id is not None
    assert fake.aes_key is not None and len(fake.aes_key) == 16

async def test_accented_password_is_sent_as_utf8():
    fake = FakeDeco(password="sécret")
    async with _client(fake) as http:
        await DecoCollector("http://deco", "sécret", http)._login()
    assert fake.id is not None

async def test_wrong_password_raises_auth_error():
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        with pytest.raises(DecoAuthError):
            await DecoCollector("http://deco", "secret", http)._login()

async def test_request_sends_a_signed_encrypted_payload_and_reads_the_reply():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    async with _client(fake) as http:
        deco = DecoCollector("http://deco", "secret", http)
        await deco._login()
        assert await deco._request("admin/client", "client_list", {"operation": "read"}) == {
            "error_code": 0,
            "result": {"client_list": [{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}]},
        }

async def test_password_is_never_logged(caplog):
    caplog.set_level(logging.DEBUG)
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        with pytest.raises(DecoAuthError):
            await DecoCollector("http://deco", "SECRET-PW", http)._login()
    assert "SECRET-PW" not in caplog.text
```

Note : dans `test_deco_login.py`, importer le faux routeur avec `from fake_deco import FakeDeco` (`pythonpath = ["tests"]` est déjà configuré).

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_deco_login.py -v`
Attendu : ÉCHEC (`ImportError: cannot import name 'DecoCollector'`).

- [ ] **Étape 3 : implémenter dans `agent/src/reseau_agent/collectors/deco.py`**

Ajouter les imports `base64`, `hashlib`, `json`, `secrets`, `httpx`, puis :

```python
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
```

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_deco_login.py -v`
Attendu : SUCCÈS (5 tests).

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/collectors/deco.py agent/tests/fake_deco.py agent/tests/test_deco_login.py
git commit -m "VAO-61 : session locale du Deco (défi, RSA, AES, requête signée)"
```

---

### Task 4 : Lecture des appareils connectés du Deco

**Fichiers :**
- Modifier : `agent/src/reseau_agent/collectors/deco.py`
- Modifier : `agent/tests/fake_deco.py` (réponses d'expiration et de corps vide)
- Test : `agent/tests/test_deco_clients.py`

**Interfaces :**
- Consomme : `DecoCollector._login` et `._request` de la tâche 3.
- Produit :
  - `AUTH_ERROR = "Deco : mot de passe refusé"`, `UNREACHABLE_ERROR = "Deco injoignable"`, `UNREADABLE_ERROR = "Deco : réponse illisible"`
  - `async def fetch_network(self, now: datetime) -> NetworkSnapshot`
  - `def _decode_name(value: object) -> str | None`

- [ ] **Étape 1 : écrire le test qui échoue**

Compléter `FakeDeco` avec `expire_once: bool = False` et `empty_body: bool = False` : au premier appel `/admin/client`, si `expire_once`, répondre `{"error_code": -5002}` chiffré ; si `empty_body`, répondre un texte vide.

```python
# agent/tests/test_deco_clients.py
import base64
from datetime import datetime, timezone

import httpx

from fake_deco import FakeDeco
from reseau_agent.collectors.deco import AUTH_ERROR, UNREADABLE_ERROR, UNREACHABLE_ERROR, DecoCollector

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M1, M2 = "00:53:00:00:00:01", "00:53:00:00:00:02"

def _client(fake):
    return httpx.AsyncClient(transport=httpx.MockTransport(fake))

async def test_fetch_network_parses_clients_and_never_keeps_the_ip():
    fake = FakeDeco(clients=[
        {"mac": "AA-BB-CC-DD-EE-01", "name": "Salon", "online": True, "connection_type": "band5", "ip": "192.168.1.50"},
        {"mac": "AA-BB-CC-DD-EE-02", "name": "PC", "online": False, "connection_type": "wired", "ip": "192.168.1.51"},
    ])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.ok is True and snapshot.error is None
    assert [(d.mac, d.hostname, d.link, d.online) for d in snapshot.devices] == [
        ("AA:BB:CC:DD:EE:01", "Salon", "wifi", True),
        ("AA:BB:CC:DD:EE:02", "PC", "wired", False),
    ]
    assert "192.168.1.5" not in repr(snapshot)

async def test_fetch_network_skips_rows_without_a_valid_mac():
    fake = FakeDeco(clients=[{"mac": "pas-une-mac", "name": "X"}, {"name": "Y"}])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.devices == [] and snapshot.ok is True

async def test_fetch_network_decodes_base64_names_and_falls_back():
    encoded = base64.b64encode("Bureau".encode()).decode()
    fake = FakeDeco(clients=[
        {"mac": "AA-BB-CC-DD-EE-01", "name": encoded},
        {"mac": "AA-BB-CC-DD-EE-02", "name": "TV5"},
    ])
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert [d.hostname for d in snapshot.devices] == ["Bureau", "TV5"]

async def test_fetch_network_relogs_once_on_expired_session():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    fake.expire_once = True
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert snapshot.ok is True and fake.client_calls == 2

async def test_fetch_network_wrong_password_is_clean():
    fake = FakeDeco(password="autre")
    async with _client(fake) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.devices, snapshot.error) == (False, [], AUTH_ERROR)

async def test_fetch_network_unreachable_is_clean():
    def handler(request):
        raise httpx.ConnectError("boom")
    async with _client(handler) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.devices, snapshot.error) == (False, [], UNREACHABLE_ERROR)

async def test_fetch_network_timeout_is_clean():
    def handler(request):
        raise httpx.TimeoutException("slow")
    async with _client(handler) as http:
        snapshot = await DecoCollector("http://deco", "secret", http).fetch_network(NOW)
    assert (snapshot.ok, snapshot.error) == (False, UNREACHABLE_ERROR)

async def test_fetch_network_empty_body_is_readable_error_and_clears_the_session():
    fake = FakeDeco(clients=[{"mac": "AA-BB-CC-DD-EE-01", "name": "Salon"}])
    fake.empty_body = True
    async with _client(fake) as http:
        deco = DecoCollector("http://deco", "secret", http)
        snapshot = await deco.fetch_network(NOW)
        assert deco._id is None
    assert (snapshot.ok, snapshot.error) == (False, UNREADABLE_ERROR)
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_deco_clients.py -v`
Attendu : ÉCHEC (`ImportError: cannot import name 'AUTH_ERROR'`).

- [ ] **Étape 3 : implémenter dans `agent/src/reseau_agent/collectors/deco.py`**

Ajouter les constantes, `_decode_name`, et :

```python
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
        )
    return [found[mac] for mac in sorted(found)]
```

Puis la méthode :

```python
    async def fetch_network(self, now: datetime) -> NetworkSnapshot:
        try:
            if self._id is None:
                await self._login()
            try:
                answer = await self._request(
                    "admin/client", "client_list", {"operation": "read"}
                )
            except DecoUnreadableError:
                await self._login()
                answer = await self._request(
                    "admin/client", "client_list", {"operation": "read"}
                )
            clients = answer.get("result", {}).get("client_list")
            if not isinstance(clients, list):
                raise DecoUnreadableError("client_list absent")
            return NetworkSnapshot(_clients(clients, now), now, True, None)
        except DecoAuthError:
            return NetworkSnapshot([], now, False, AUTH_ERROR)
        except DecoUnreadableError:
            return NetworkSnapshot([], now, False, UNREADABLE_ERROR)
        except (httpx.HTTPError, ValueError, KeyError, TypeError):
            self._clear_session()
            return NetworkSnapshot([], now, False, UNREACHABLE_ERROR)
```

Note : importer `NetworkDevice` et `NetworkSnapshot` depuis `reseau_agent.models`, et `datetime`.

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_deco_clients.py -v`
Attendu : SUCCÈS (8 tests).

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/collectors/deco.py agent/tests/fake_deco.py agent/tests/test_deco_clients.py
git commit -m "VAO-61 : lecture des clients Deco (client_list, noms, MAC, jamais d'IP)"
```

---

### Task 5 : Fusion des sources par MAC

**Fichiers :**
- Modifier : `agent/src/reseau_agent/network.py`
- Modifier : `doc/superpowers/specs/statistiques-modele-de-donnees.md` (note « plusieurs sources »)
- Test : `agent/tests/test_network_merge.py`

**Interfaces :**
- Consomme : `NetworkSnapshot`, `NetworkDevice` (existants).
- Produit : `def merge_snapshots(snapshots: list[NetworkSnapshot], now: datetime) -> NetworkSnapshot` - les sources sont passées par ordre de priorité (nom et fabricant de la première non vide gagnent) ; le lien Wi-Fi prime toujours ; `ok` si au moins une source a répondu.

- [ ] **Étape 1 : écrire le test qui échoue**

```python
# agent/tests/test_network_merge.py
from datetime import datetime, timedelta, timezone

from reseau_agent.models import NetworkDevice, NetworkSnapshot
from reseau_agent.network import merge_snapshots

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M = "00:53:00:00:00:01"
LATER = NOW + timedelta(minutes=1)

def _dev(mac=M, name=None, link="wired", online=True, vendor=None, at=NOW):
    return NetworkDevice(mac, name, vendor, link, online, at)

def _snap(devices, ok=True, error=None):
    return NetworkSnapshot(devices, NOW, ok, error)

def test_merge_keeps_one_row_per_mac_and_takes_the_first_name():
    merged = merge_snapshots([_snap([_dev(name="Salon Deco", link="wifi")]),
                              _snap([_dev(name="salon-freebox")])], NOW)
    assert len(merged.devices) == 1
    assert merged.devices[0].hostname == "Salon Deco"

def test_merge_prefers_wifi_whatever_the_order():
    merged = merge_snapshots([_snap([_dev(link="wired")]), _snap([_dev(link="wifi")])], NOW)
    assert merged.devices[0].link == "wifi"

def test_merge_keeps_online_if_any_source_sees_it():
    merged = merge_snapshots([_snap([_dev(online=False)]), _snap([_dev(online=True)])], NOW)
    assert merged.devices[0].online is True

def test_merge_keeps_the_most_recent_sighting():
    merged = merge_snapshots([_snap([_dev(at=NOW)]), _snap([_dev(at=LATER)])], NOW)
    assert merged.devices[0].seen_at == LATER

def test_merge_is_ok_if_one_source_answered():
    merged = merge_snapshots([_snap([], ok=False, error="Deco injoignable"), _snap([])], NOW)
    assert merged.ok is True and merged.error is None

def test_merge_joins_errors_when_all_sources_fail():
    merged = merge_snapshots([_snap([], ok=False, error="box injoignable"),
                              _snap([], ok=False, error="Deco injoignable")], NOW)
    assert merged.ok is False
    assert merged.error == "box injoignable · Deco injoignable"

def test_merge_without_source_is_a_clean_state():
    merged = merge_snapshots([], NOW)
    assert (merged.ok, merged.devices, merged.error) == (False, [], "aucune source réseau")
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_network_merge.py -v`
Attendu : ÉCHEC (`ImportError: cannot import name 'merge_snapshots'`).

- [ ] **Étape 3 : implémenter dans `agent/src/reseau_agent/network.py`**

```python
def merge_snapshots(snapshots: list[NetworkSnapshot], now: datetime) -> NetworkSnapshot:
    """Fusionne les sources par MAC ; l'ordre reçu est l'ordre de priorité des noms."""
    merged: dict[str, NetworkDevice] = {}
    for snapshot in snapshots:
        for device in snapshot.devices:
            previous = merged.get(device.mac)
            if previous is None:
                merged[device.mac] = device
                continue
            merged[device.mac] = NetworkDevice(
                mac=device.mac,
                hostname=previous.hostname or device.hostname,
                vendor=previous.vendor or device.vendor,
                link="wifi" if "wifi" in (previous.link, device.link) else previous.link,
                online=previous.online or device.online,
                seen_at=max(previous.seen_at, device.seen_at),
            )
    ok = any(snapshot.ok for snapshot in snapshots)
    error = None
    if not ok:
        errors = [s.error for s in snapshots if s.error]
        error = " · ".join(errors) if errors else "aucune source réseau"
    return NetworkSnapshot(list(merged.values()), now, ok, error)
```

Ajouter dans `doc/superpowers/specs/statistiques-modele-donnees.md` (à côté de la ligne `network_devices`) : « Depuis VAO-61, l'inventaire a plusieurs sources (Freebox et mesh Deco) ; elles sont fusionnées par MAC avant l'écriture, le schéma ne change pas. »

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_network_merge.py -v`
Attendu : SUCCÈS (7 tests).

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/network.py agent/tests/test_network_merge.py doc/superpowers/specs/statistiques-modele-donnees.md
git commit -m "VAO-61 : fusion par MAC des sources réseau"
```

---

### Task 6 : Cycle multi-sources, backoff et premier sondage silencieux

**Fichiers :**
- Modifier : `agent/src/reseau_agent/main.py`
- Test : `agent/tests/test_cycle_deco.py`

**Interfaces :**
- Consomme : `merge_snapshots` (tâche 5), `DecoCollector`, `AUTH_ERROR` (tâches 3-4).
- Produit : `Deps.deco: DecoCollector | None = None`, `Deps.freebox_network_next_at: float = 0.0`, `Deps.deco_network_next_at: float = 0.0`, `Deps.deco_baseline_loaded: bool = False`, constante `DECO_BASELINE_KEY = "network_deco_baseline"`, constante `NETWORK_RETRY_AFTER_AUTH = 3600`.

- [ ] **Étape 1 : écrire le test qui échoue**

```python
# agent/tests/test_cycle_deco.py
from datetime import datetime, timedelta, timezone

from reseau_agent.alerts import AlertTracker
from reseau_agent.collectors.deco import AUTH_ERROR
from reseau_agent.main import DECO_BASELINE_KEY, Deps, maybe_poll_network
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot
from reseau_agent.network import list_devices_for_api
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)
M1, M2, M5 = "00:53:00:00:00:01", "00:53:00:00:00:02", "00:53:00:00:00:05"

class FakeCollector:
    def __init__(self, snapshot):
        self.snapshot = snapshot
        self.calls = 0
    async def fetch_network(self, now):
        self.calls += 1
        return self.snapshot

class FakeHa:
    async def check(self, now):
        return CheckResult("home_assistant", True, None, {"entities": 0}, now)

class FakeNotifier:
    def __init__(self):
        self.sent = []
    async def send(self, title, message):
        self.sent.append((title, message))
        return True

def _snapshot(devices, ok=True, error=None):
    return NetworkSnapshot(devices, NOW, ok, error)

def _device(mac, name):
    return NetworkDevice(mac, name, None, "wifi", True, NOW)

def make_deps(freebox, deco, notifier=None):
    store = Store(":memory:")
    return Deps(store, FakeHa(), freebox, AlertTracker(store), notifier or FakeNotifier(),
                ["switch.a"], deco=deco), store

async def test_deco_devices_are_merged_into_the_inventory():
    deps, store = make_deps(FakeCollector(_snapshot([_device(M1, "PC")])),
                            FakeCollector(_snapshot([_device(M2, "Tablette")])))
    await maybe_poll_network(deps, NOW, 0.0)
    assert {r["mac"] for r in store.list_network_devices()} == {M1, M2}

async def test_first_deco_poll_is_silent_and_hides_the_new_badge():
    notifier = FakeNotifier()
    deps, store = make_deps(FakeCollector(_snapshot([])),
                            FakeCollector(_snapshot([_device(M2, "Tablette")])), notifier)
    deps.network_baseline_loaded = True
    await maybe_poll_network(deps, NOW, 0.0)
    assert notifier.sent == []
    row = store.conn.execute("SELECT first_seen_at FROM network_devices WHERE mac = ?", (M2,)).fetchone()
    assert row[0] < to_iso(NOW - timedelta(hours=24))
    assert store.get_kv(DECO_BASELINE_KEY) == "1"
    assert list_devices_for_api(store, None, NOW)["devices"][0]["new"] is False

async def test_a_really_new_device_alerts_after_the_baseline():
    notifier = FakeNotifier()
    deco = FakeCollector(_snapshot([_device(M2, "Tablette")]))
    deps, store = make_deps(FakeCollector(_snapshot([])), deco, notifier)
    deps.network_baseline_loaded = True
    await maybe_poll_network(deps, NOW, 0.0)
    deco.snapshot = _snapshot([_device(M2, "Tablette"), _device(M5, "Imprimante")])
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert notifier.sent == [("Nouvel appareil réseau", "Nouvel appareil détecté sur le réseau : Imprimante")]

async def test_deco_auth_error_backs_off_one_hour():
    deco = FakeCollector(_snapshot([], ok=False, error=AUTH_ERROR))
    deps, _ = make_deps(FakeCollector(_snapshot([])), deco)
    await maybe_poll_network(deps, NOW, 0.0)
    assert deps.deco_network_next_at == 3600.0
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert deco.calls == 1

async def test_freebox_rights_error_does_not_block_the_deco():
    freebox = FakeCollector(_snapshot([], ok=False, error="droits Réseau/DHCP insuffisants"))
    deco = FakeCollector(_snapshot([]))
    deps, _ = make_deps(freebox, deco)
    await maybe_poll_network(deps, NOW, 0.0)
    assert deps.freebox_network_next_at == 3600.0
    await maybe_poll_network(deps, NOW + timedelta(minutes=5), 300.0)
    assert freebox.calls == 1 and deco.calls == 2

async def test_crashing_deco_does_not_stop_the_freebox():
    class Crashing:
        async def fetch_network(self, now):
            raise RuntimeError("boom")
    deps, store = make_deps(FakeCollector(_snapshot([_device(M1, "PC")])), Crashing())
    await maybe_poll_network(deps, NOW, 0.0)
    assert {r["mac"] for r in store.list_network_devices()} == {M1}
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_cycle_deco.py -v`
Attendu : ÉCHEC (`ImportError: cannot import name 'DECO_BASELINE_KEY'`).

- [ ] **Étape 3 : implémenter dans `agent/src/reseau_agent/main.py`**

- Importer `AUTH_ERROR` depuis `reseau_agent.collectors.deco`, `NetworkSnapshot` depuis `models`, et adapter les imports existants.
- Constantes : `NETWORK_RETRY_AFTER_AUTH = 3600`, `DECO_BASELINE_KEY = "network_deco_baseline"`, `BASELINE_BACKDATE = timedelta(hours=25)`.
- `Deps` : ajouter les quatre champs de l'interface en fin de dataclass (valeurs par défaut).
- Remplacer `maybe_poll_network` par deux petits sondages isolés et le corps suivant :

```python
async def _poll_freebox(deps: Deps, now: datetime, loop_time: float) -> NetworkSnapshot | None:
    try:
        snapshot = await deps.freebox.fetch_network(now)
    except Exception:
        log.exception("échec du sondage réseau Freebox")
        return None
    if not snapshot.ok and snapshot.error == "droits Réseau/DHCP insuffisants":
        deps.freebox_network_next_at = loop_time + NETWORK_RETRY_AFTER_RIGHTS
    return snapshot


async def _poll_deco(deps: Deps, now: datetime, loop_time: float) -> NetworkSnapshot | None:
    try:
        snapshot = await deps.deco.fetch_network(now)
    except Exception:
        log.exception("échec du sondage réseau Deco")
        return None
    if not snapshot.ok and snapshot.error == AUTH_ERROR:
        deps.deco_network_next_at = loop_time + NETWORK_RETRY_AFTER_AUTH
    return snapshot


async def maybe_poll_network(deps: Deps, now: datetime, loop_time: float) -> None:
    if loop_time < deps.network_next_at:
        return
    deps.network_next_at = loop_time + NETWORK_SECONDS
    polls = []
    if loop_time >= deps.freebox_network_next_at:
        polls.append(("freebox", _poll_freebox(deps, now, loop_time)))
    if deps.deco is not None and loop_time >= deps.deco_network_next_at:
        polls.append(("deco", _poll_deco(deps, now, loop_time)))
    if not polls:
        return
    results = await asyncio.gather(*(coro for _, coro in polls))
    # Une source qui plante ne laisse aucune trace ce cycle-là (comportement d'avant).
    polled = [(name, result) for (name, _), result in zip(polls, results) if result is not None]
    if not polled:
        return
    polled = [(name, result) for (name, _), result in zip(polls, results)]
    # Le nom choisi dans l'app Deco prime sur celui de la Freebox : Deco d'abord.
    by_name = dict(polled)
    priority = [by_name[name] for name in ("deco", "freebox") if name in by_name]
    merged = merge_snapshots(priority, now)
    first_deco = (
        not deps.deco_baseline_loaded
        and any(name == "deco" and result.ok for name, result in polled)
    )
    try:
        record_snapshot(
            deps.store, merged,
            first_seen_at=now - BASELINE_BACKDATE if first_deco else None,
        )
    except Exception:
        log.exception("échec enregistrement réseau")
        return
    if first_deco:
        deps.deco_baseline_loaded = True
        deps.store.set_kv(DECO_BASELINE_KEY, "1")
        return
    if not merged.ok:
        return
    # ... suite inchangée : known, amorçage Freebox, find_new_named_devices, ntfy ...
```

- `network.record_snapshot` : ajouter `first_seen_at: datetime | None = None` (mot-clé), transmis à `store.upsert_network_devices(..., first_seen_at=first_seen_at)`.
- `store.upsert_network_devices` : ajouter `first_seen_at: datetime | None = None` ; à l'insertion, `first_seen = to_iso(first_seen_at or d.seen_at)`.
- `serve()` : `deco = DecoCollector(cfg.deco_host, cfg.deco_password, http) if cfg.deco_host else None`, passer `deco=deco` à `Deps`, et `deps.deco_baseline_loaded = store.get_kv(DECO_BASELINE_KEY) == "1"`.

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_cycle_deco.py -v`
Attendu : SUCCÈS (6 tests). Puis relancer toute la suite agent pour vérifier l'absence de régression : `python -m pytest -q`.

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/main.py agent/src/reseau_agent/network.py agent/src/reseau_agent/store.py agent/tests/test_cycle_deco.py
git commit -m "VAO-61 : sondage multi-sources, backoff par source et référence silencieuse du Deco"
```

---

### Task 7 : État des sources dans `/network`

**Fichiers :**
- Modifier : `agent/src/reseau_agent/network.py`
- Modifier : `agent/src/reseau_agent/main.py`
- Test : `agent/tests/test_api_network_sources.py`

**Interfaces :**
- Consomme : `record_snapshot` (tâche 6) et la liste `polled` de `maybe_poll_network`.
- Produit :
  - `NETWORK_SOURCES_KEY = "network_sources"` dans `network.py`
  - `record_snapshot(..., sources: list[dict] | None = None)`
  - champ `sources` dans la réponse de `list_devices_for_api` : `[{"name": "freebox" | "deco", "ok": bool, "error": str | None, "polled_at": str}]`

- [ ] **Étape 1 : écrire le test qui échoue**

```python
# agent/tests/test_api_network_sources.py
import json
from datetime import datetime, timezone

from reseau_agent.main import Deps, maybe_poll_network
from reseau_agent.models import CheckResult, NetworkDevice, NetworkSnapshot
from reseau_agent.network import list_devices_for_api
from reseau_agent.alerts import AlertTracker
from reseau_agent.store import Store
from reseau_agent.timeutil import to_iso

NOW = datetime(2026, 12, 15, 20, 0, tzinfo=timezone.utc)

class FakeCollector:
    def __init__(self, snapshot):
        self.snapshot = snapshot
    async def fetch_network(self, now):
        return self.snapshot

class FakeHa:
    async def check(self, now):
        return CheckResult("home_assistant", True, None, {}, now)

class FakeFreebox:
    async def check(self, now):
        return CheckResult("freebox", True, None, {}, now)

class FakeNotifier:
    async def send(self, title, message):
        return True

async def test_network_payload_lists_each_polled_source():
    store = Store(":memory:")
    deps = Deps(store, FakeHa(), FakeFreebox(), AlertTracker(store), FakeNotifier(), ["switch.a"],
                deco=FakeCollector(NetworkSnapshot([], NOW, False, "Deco injoignable")))
    deps.freebox = FakeCollector(NetworkSnapshot(
        [NetworkDevice("00:53:00:00:00:01", "PC", None, "wired", True, NOW)], NOW, True, None))
    await maybe_poll_network(deps, NOW, 0.0)
    payload = list_devices_for_api(store, None, NOW)
    assert payload["sources"] == [
        {"name": "freebox", "ok": True, "error": None, "polled_at": to_iso(NOW)},
        {"name": "deco", "ok": False, "error": "Deco injoignable", "polled_at": to_iso(NOW)},
    ]
    assert payload["available"] is True
    assert "ip" not in json.dumps(payload["devices"][0])
```

- [ ] **Étape 2 : lancer le test, vérifier l'échec**

Run : `python -m pytest tests/test_api_network_sources.py -v`
Attendu : ÉCHEC (`KeyError: 'sources'`).

- [ ] **Étape 3 : implémenter**

- `network.py` : `NETWORK_SOURCES_KEY = "network_sources"` ; dans `record_snapshot(..., sources=None)`, après l'enregistrement : `if sources is not None: store.set_kv(NETWORK_SOURCES_KEY, json.dumps(sources))` ; dans `list_devices_for_api`, ajouter `"sources": json.loads(store.get_kv(NETWORK_SOURCES_KEY) or "[]")` au dictionnaire retourné (importer `json`).
- `main.py` : construire `sources = [{"name": name, "ok": result.ok, "error": result.error, "polled_at": to_iso(result.polled_at)} for name, result in polled]` (importer `to_iso` depuis `reseau_agent.timeutil`) et la passer à `record_snapshot(..., sources=sources)`.

- [ ] **Étape 4 : relancer le test, vérifier le succès**

Run : `python -m pytest tests/test_api_network_sources.py -v`
Attendu : SUCCÈS (1 test). Puis `python -m pytest -q` : toute la suite verte.

- [ ] **Étape 5 : commit**

```powershell
git add agent/src/reseau_agent/network.py agent/src/reseau_agent/main.py agent/tests/test_api_network_sources.py
git commit -m "VAO-61 : état des sources réseau dans /network"
```

---

## Après le plan

- Spike sur le vrai S1900 (avec le mot de passe saisi par l'utilisateur dans `config.toml`) : confirmer les champs de `client_list`, le compte accepté et le verrouillage éventuel ; ajuster le parseur si besoin.
- Vérification sur le S25 et la tablette (l'app ne change pas, mais l'écran Réseau doit afficher les appareils Deco).
- Mettre à jour le ticket VAO-61 avec le plan et les résultats.
