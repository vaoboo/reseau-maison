# VAO-76 : suivis par entité, sélection par appareil (agent + app)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** L'utilisateur peut suivre/ne plus suivre une entité depuis l'écran de détail ; chaque appareil Android a sa propre sélection, stockée par l'agent ; l'agent ne suit (statistiques, coupures, composants) que les entités suivies par au moins un appareil.

**Architecture:** L'app envoie sa sélection à l'agent (`GET/PUT /followed`, en-tête `X-Device-Id` = UUID généré et stocké localement sur chaque appareil). L'agent persiste une ligne par (appareil, entité) dans la table `followed_entities` (schéma v6) et la restitue à l'appareil appelant. La collecte de l'agent est limitée à l'union des sélections ; une entité disparue de Home Assistant est retirée automatiquement de toutes les sélections.

**Tech Stack:** Agent Python (FastAPI, SQLite, pytest) ; app Android (Kotlin, Compose, OkHttp, kotlinx.serialization, JUnit + MockWebServer).

**Spec:** Ticket Linear VAO-76 (décisions utilisateur des 16-17/12/2026) + maquette validée `doc/superpowers/maquettes/V3.8_maquette_suivis_entites_v3.html` + `doc/superpowers/specs/app-v3-design.md`.

## Global Constraints

- **TDD strict** : nouveau fichier de test d'abord, phase RED prouvée, puis code applicatif. Ne jamais modifier un fichier de test déjà suivi par Git.
- **Aucune nouvelle dépendance** (ni Android ni agent).
- **Aucune IP, aucun jeton, aucun nom d'appareil réel** dans le code, les commits, les tests ou les tickets.
- **Parcours build/UI uniquement sur la tablette Galaxy Tab A9 (SM-X110)**, en paysage (`wm user-rotation lock 1`, restauré après). Plus de parcours sur le S25.
- Chaque commit : préfixe `VAO-76 : …` + annotation `tok:N` (tokens réels de la session ; pour un sous-agent, total non-cache de sa session relevé dans `opencode.db`).
- Commits locaux uniquement pour Dave/Théo : aucun push, aucun merge (les PR sont ouvertes par le leader après tests).
- Textes d'interface en français ; libellés validés : « Suivi », « Non suivi », « Non enregistré », « Réessayer », écran « Suivis ».
- La règle « l'application reste en lecture seule » est remplacée pour cette fonctionnalité : l'app peut écrire **uniquement** la sélection de suivi (endpoint dédié). Aucune autre écriture.
- L'identifiant d'appareil est un UUID généré localement au premier lancement, jamais partagé entre appareils.

## Review Focus

- **Agent injoignable pendant un basculement de suivi** : l'utilisateur tape `Suivre`, le PUT échoue → la sélection affichée ne doit **pas** changer, l'état affiche « Non enregistré » + « Réessayer » (test dans Task 5).
- **Sélection vide (par défaut)** : PUT `[]` doit être accepté et tout dé-suivre ; l'agent ne suit alors plus aucune entité (test dans Tasks 2 et 3).
- **Deux appareils** : la sélection de l'un ne doit jamais apparaître chez l'autre, et l'agent suit l'union (test dans Tasks 1, 2 et 3).
- **Entité disparue de Home Assistant** : retirée automatiquement de toutes les sélections à la réception d'un cycle HA complet ; jamais retirée quand HA est injoignable (test dans Task 3).
- **Ancien agent sans `/followed` (404)** : l'app ne doit pas planter ni afficher un bouton inopérant (test dans Task 4).

---

### Task 1 : Agent — schéma v6 et stockage de la sélection par appareil

**Files:**
- Modify: `agent/src/reseau_agent/schema.py` (`SCHEMA_VERSION`, `ensure_schema`, nouvelle `migrate_v5_to_v6`)
- Modify: `agent/src/reseau_agent/store.py` (méthodes de sélection)
- Test: `agent/tests/test_followed_store.py` (nouveau)
- Doc: `doc/superpowers/specs/statistiques-modele-de-donnees.md` (table v6)

**Interfaces:**
- Consumes: `Store.conn` (sqlite3), `kv` (déjà en place).
- Produces:
  - `SCHEMA_VERSION = 6`, `migrate_v5_to_v6(conn) -> None`
  - `Store.set_followed(device_id: str, entity_ids: list[str], now: datetime) -> list[str]` (remplace la sélection de CET appareil, renvoie la liste triée)
  - `Store.followed(device_id: str) -> list[str]` (triée, `[]` par défaut)
  - `Store.followed_union() -> set[str]`
  - `Store.prune_followed(known_ids: set[str]) -> int` (supprime les lignes dont l'entité n'est plus connue)

- [ ] **Step 1 : écrire le test qui échoue** (`agent/tests/test_followed_store.py`)

```python
from datetime import datetime, timezone

from reseau_agent.schema import SCHEMA_VERSION, connect, ensure_schema
from reseau_agent.store import Store

NOW = datetime(2026, 12, 17, 10, 0, tzinfo=timezone.utc)


def test_followed_is_empty_by_default_and_sorted(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    assert store.followed("dev-1") == []
    assert store.set_followed("dev-1", ["light.b", "light.a"], NOW) == ["light.a", "light.b"]
    assert store.followed("dev-1") == ["light.a", "light.b"]


def test_set_followed_replaces_only_that_device(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a"], NOW)
    store.set_followed("dev-2", ["switch.b"], NOW)
    store.set_followed("dev-1", ["sensor.c"], NOW)
    assert store.followed("dev-1") == ["sensor.c"]
    assert store.followed("dev-2") == ["switch.b"]


def test_set_followed_accepts_an_empty_selection(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a"], NOW)
    assert store.set_followed("dev-1", [], NOW) == []
    assert store.followed("dev-1") == []


def test_followed_union_merges_devices_without_duplicates(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a", "light.b"], NOW)
    store.set_followed("dev-2", ["light.b", "switch.c"], NOW)
    assert store.followed_union() == {"light.a", "light.b", "switch.c"}


def test_prune_followed_removes_entities_gone_from_home_assistant(tmp_path):
    store = Store(str(tmp_path / "a.db"))
    store.set_followed("dev-1", ["light.a", "light.gone"], NOW)
    store.set_followed("dev-2", ["light.gone"], NOW)
    assert store.prune_followed({"light.a"}) == 2
    assert store.followed("dev-1") == ["light.a"]
    assert store.followed("dev-2") == []


def test_migration_v5_to_v6_is_idempotent(tmp_path):
    conn = connect(str(tmp_path / "a.db"))
    ensure_schema(conn)
    assert SCHEMA_VERSION >= 6
    assert conn.execute("PRAGMA user_version").fetchone()[0] == SCHEMA_VERSION
    assert conn.execute("SELECT name FROM sqlite_master WHERE type='table' AND name='followed_entities'").fetchone()
    ensure_schema(conn)  # second appel : no-op
```

- [ ] **Step 2 : lancer le test, vérifier l'échec**

Run : `agent/.venv/Scripts/python.exe -m pytest agent/tests/test_followed_store.py -q`
Attendu : FAIL (`ImportError`/`AttributeError` : pas de `followed_entities`, pas de `set_followed`).

- [ ] **Step 3 : implémenter**

`schema.py` :
```python
SCHEMA_VERSION = 6

def migrate_v5_to_v6(conn: sqlite3.Connection) -> None:
    """VAO-76 (v6) : sélection de suivi par appareil Android."""
    if _user_version(conn) >= 6:
        return
    with _transaction(conn):
        conn.execute("""
            CREATE TABLE followed_entities (
              device_id   TEXT NOT NULL,
              entity_id   TEXT NOT NULL,
              followed_at TEXT NOT NULL,
              PRIMARY KEY (device_id, entity_id)
            )
        """)
        conn.execute("CREATE INDEX ix_followed_entities_entity ON followed_entities(entity_id)")
        conn.execute("PRAGMA user_version = 6")
```
et dans `ensure_schema` : `if version < 6: migrate_v5_to_v6(conn)` (après le bloc v5).

`store.py` (dans `Store`) :
```python
def set_followed(self, device_id: str, entity_ids: list[str], now: datetime) -> list[str]:
    """VAO-76 : remplace la sélection de CET appareil (une ligne par entité)."""
    ids = sorted({e for e in entity_ids if isinstance(e, str) and e})
    at = to_iso(now)
    with self.conn:
        self.conn.execute("DELETE FROM followed_entities WHERE device_id = ?", (device_id,))
        self.conn.executemany(
            "INSERT INTO followed_entities (device_id, entity_id, followed_at) VALUES (?,?,?)",
            [(device_id, e, at) for e in ids],
        )
    return ids

def followed(self, device_id: str) -> list[str]:
    return [r[0] for r in self.conn.execute(
        "SELECT entity_id FROM followed_entities WHERE device_id = ? ORDER BY entity_id", (device_id,))]

def followed_union(self) -> set[str]:
    return {r[0] for r in self.conn.execute("SELECT DISTINCT entity_id FROM followed_entities")}

def prune_followed(self, known_ids: set[str]) -> int:
    """VAO-76 : une entité disparue de Home Assistant quitte toutes les sélections."""
    placeholders = ",".join("?" * len(known_ids)) or "''"
    with self.conn:
        return self.conn.execute(
            f"DELETE FROM followed_entities WHERE entity_id NOT IN ({placeholders})",
            tuple(known_ids),
        ).rowcount
```

- [ ] **Step 4 : relancer les tests**

Run : `agent/.venv/Scripts/python.exe -m pytest agent/tests/test_followed_store.py agent/tests/test_schema.py agent/tests/test_v36_schema.py -q`
Attendu : PASS (les anciens tests de schéma restent verts).

- [ ] **Step 5 : commit**

`VAO-76 : agent, sélection de suivi par appareil (schéma v6) tok:N`

---

### Task 2 : Agent — endpoints `GET`/`PUT /followed`

**Files:**
- Modify: `agent/src/reseau_agent/api.py` (`create_app(...)`, routes)
- Modify: `agent/src/reseau_agent/main.py` (câblage dans `serve`)
- Test: `agent/tests/test_api_followed.py` (nouveau)

**Interfaces:**
- Consumes: `Store.followed`, `Store.set_followed` (Task 1).
- Produces (contrat verrouillé) :
  - En-tête `X-Device-Id` (obligatoire) sur les deux routes.
  - `GET /followed` → 200 `{"device_id": "...", "entity_ids": [...]}` ; 400 `{"error": "device_id_required"}` si en-tête absent ou vide ; 401 sans jeton.
  - `PUT /followed` corps `{"entity_ids": ["..."]}` → remplace, renvoie la même forme que GET ; 422 si le corps n'a pas le bon type ; 400 comme GET.

- [ ] **Step 1 : test qui échoue**

```python
def _client(followed_get=None, followed_set=None):
    latest = _latest()  # même helper que test_api.py
    app = create_app(
        TOKEN, lambda: latest, _states,
        followed_get=followed_get, followed_set=followed_set,
    )
    return TestClient(app)


def test_followed_round_trip_per_device():
    data: dict[str, list[str]] = {}
    client = _client(lambda d: data.get(d, []), lambda d, ids: data.__setitem__(d, ids))
    h = {"Authorization": f"Bearer {TOKEN}"}
    assert client.get("/followed", headers={**h, "X-Device-Id": "dev-1"}).json() == {"device_id": "dev-1", "entity_ids": []}
    r = client.put("/followed", headers={**h, "X-Device-Id": "dev-1"}, json={"entity_ids": ["light.a"]})
    assert r.status_code == 200 and r.json()["entity_ids"] == ["light.a"]
    assert client.get("/followed", headers={**h, "X-Device-Id": "dev-2"}).json()["entity_ids"] == []


def test_followed_requires_a_device_id():
    client = _client(lambda d: [], lambda d, ids: None)
    h = {"Authorization": f"Bearer {TOKEN}"}
    assert client.get("/followed", headers=h).status_code == 400
    assert client.put("/followed", headers=h, json={"entity_ids": []}).status_code == 400


def test_followed_requires_the_token():
    client = _client(lambda d: [], lambda d, ids: None)
    assert client.get("/followed", headers={"X-Device-Id": "dev-1"}).status_code == 401
```

(Adapter les imports/helpers à `test_api.py` existant : `TOKEN`, `_latest()`, `_states`.)

- [ ] **Step 2 : RED** : `python -m pytest agent/tests/test_api_followed.py -q` → FAIL (`create_app` n'accepte pas `followed_get`).

- [ ] **Step 3 : implémenter**

`api.py` :
```python
# VAO-76 : sélection de suivi par appareil (lue / remplacée).
FollowedGet = Callable[[str], list[str]]
FollowedSet = Callable[[str, list[str]], list[str]]

class FollowedBody(BaseModel):
    entity_ids: list[str] = []
```
(import `BaseModel` depuis `pydantic`, `Body` implicite.)

Dans `create_app(...)` ajouter `followed_get: FollowedGet | None = None, followed_set: FollowedSet | None = None`, puis :
```python
def _device(x_device_id: str | None) -> str | JSONResponse:
    if not x_device_id or not x_device_id.strip():
        return JSONResponse({"error": "device_id_required"}, status_code=400)
    return x_device_id.strip()

@app.get("/followed", dependencies=[Depends(require_token)])
async def followed_get_route(x_device_id: str | None = Header(default=None)):
    dev = _device(x_device_id)
    if isinstance(dev, JSONResponse):
        return dev
    ids = followed_get(dev) if followed_get else []
    return {"device_id": dev, "entity_ids": ids}

@app.put("/followed", dependencies=[Depends(require_token)])
async def followed_put_route(body: FollowedBody, x_device_id: str | None = Header(default=None)):
    dev = _device(x_device_id)
    if isinstance(dev, JSONResponse):
        return dev
    ids = followed_set(dev, body.entity_ids) if followed_set else []
    return {"device_id": dev, "entity_ids": ids}
```

`main.py` (`serve`) : passer
```python
followed_get=store.followed,
followed_set=lambda device_id, ids: store.set_followed(device_id, ids, datetime.now(timezone.utc)),
```

- [ ] **Step 4 : GREEN** : `python -m pytest agent/tests/test_api_followed.py agent/tests/test_api.py -q` → PASS.

- [ ] **Step 5 : commit** `VAO-76 : agent, endpoints GET/PUT /followed par appareil tok:N`

---

### Task 3 : Agent — ne suivre que l'union (et purge automatique)

**Files:**
- Modify: `agent/src/reseau_agent/main.py` (`run_cycle`)
- Test: `agent/tests/test_cycle_followed.py` (nouveau)

**Interfaces:**
- Consumes: `Store.followed_union`, `Store.prune_followed`, `parse_states`, `derive_ha_device_components`, `derive_meross_components`.
- Produces: comportement verrouillé :
  - à chaque cycle où HA répond : `prune_followed(ids de toutes les entités HA)` puis la liste d'entités enregistrée (stats/coupures) est filtrée sur `followed_union()` ; union vide ⇒ aucune entité enregistrée ;
  - les composants `ha:<device_id>` / `meross:<entity>` ne sont conservés que si l'appareil (resp. l'entité principale) a au moins une entité suivie ;
  - HA injoignable ⇒ ni purge ni changement de filtre (on garde la sélection).

- [ ] **Step 1 : test qui échoue** (`agent/tests/test_cycle_followed.py`, sur le modèle de `test_cycle.py` : `Deps` avec fakes, `run_cycle(deps, NOW, loop_time=0)`)
  - `test_unfollowed_entities_are_not_recorded` : suivre `light.a` sur dev-1, HA renvoie `light.a` + `light.b` → `entity_outages`/`entities` ne contient que `light.a`.
  - `test_no_selection_records_no_entities` : aucune sélection → `entities()` vide en base.
  - `test_entity_gone_from_ha_is_pruned` : suivre `light.gone`, HA ne renvoie plus que `light.a` → `store.followed("dev-1") == []`.
  - `test_ha_unreachable_keeps_the_selection` : HA en échec → `followed("dev-1")` inchangé.
  - `test_device_components_keep_only_followed_devices` : deux appareils HA, un seul a une entité suivie → seul son composant `ha:` est enregistré.

- [ ] **Step 2 : RED** : `python -m pytest agent/tests/test_cycle_followed.py -q` → FAIL.

- [ ] **Step 3 : implémenter** dans `run_cycle`, juste avant `record_cycle` :
```python
if entities is not None:
    deps.store.prune_followed({e.entity_id for e in entities})
    union = deps.store.followed_union()
    entities = [e for e in entities if e.entity_id in union]
else:
    union = deps.store.followed_union()
followed_device_ids = {
    device_rows[entity_id][0]
    for entity_id in union
    if entity_id in device_rows and device_rows[entity_id][0]
}
ha_components = [c for c in ha_components if c.component.removeprefix("ha:") in followed_device_ids]
meross = [c for c in meross if c.component.removeprefix("meross:") in union]
```
(si `device_rows` n'a pas la forme `(device_id, device_name)`, adapter à la structure réelle lue dans `device_components.py` ; le comportement attendu est celui des tests.)

- [ ] **Step 4 : GREEN** : `python -m pytest agent/tests/ -q` → toute la suite agent verte.

- [ ] **Step 5 : commit** `VAO-76 : agent, collecte limitee aux entites suivies (union) tok:N`

---

### Task 4 : App — identité d'appareil et client `/followed`

**Files:**
- Create: `android/app/src/main/java/fr/maison/reseau/DeviceId.kt`
- Modify: `android/app/src/main/java/fr/maison/reseau/ApiClient.kt`
- Test: `android/app/src/test/java/fr/maison/reseau/DeviceIdPrefsTest.kt` (nouveau), `android/app/src/test/java/fr/maison/reseau/FollowedApiTest.kt` (nouveau)

**Interfaces:**
- Consumes: `StringStore` (`ThemePrefs.kt`), `MockWebServer` (déjà utilisé par `ApiClientTest`).
- Produces:
  - `class DeviceIdPrefs(store: StringStore) { fun id(): String }` + `companion object { const val KEY = "device_id"; fun from(context: Context): DeviceIdPrefs }` (via `ThemePrefs.sharedStore(context)`).
  - `@Serializable data class FollowedResponse(@SerialName("device_id") val deviceId: String, @SerialName("entity_ids") val entityIds: List<String> = emptyList())`
  - `interface FollowedSource { suspend fun followed(deviceId: String): ApiResult<FollowedResponse>; suspend fun putFollowed(deviceId: String, entityIds: Set<String>): ApiResult<FollowedResponse> }`
  - `AgentApi` implémente `FollowedSource` (GET/PUT `/followed`, en-tête `X-Device-Id`, corps `{"entity_ids":[...]}` trié).

- [ ] **Step 1 : tests qui échouent**

```kotlin
class DeviceIdPrefsTest {
    private class Mem : StringStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }
    @Test fun id_is_generated_once_and_stable() {
        val mem = Mem()
        val first = DeviceIdPrefs(mem).id()
        assertTrue(first.isNotBlank())
        assertEquals(first, DeviceIdPrefs(mem).id())  // même store : même identifiant
    }
    @Test fun two_devices_get_different_ids() {
        assertNotEquals(DeviceIdPrefs(Mem()).id(), DeviceIdPrefs(Mem()).id())
    }
}
```

`FollowedApiTest` (MockWebServer, modèle `ApiClientTest`) :
- `followed_reads_the_selection` : enqueue 200 `{"device_id":"dev-1","entity_ids":["light.a"]}` → Ok, et `takeRequest().path == "/followed"`, `getHeader("X-Device-Id") == "dev-1"`, `Authorization: Bearer secret`.
- `put_followed_sends_the_sorted_selection` : enqueue 200 même corps → vérifier `request.method == "PUT"` et le corps `{"entity_ids":["light.a","light.b"]}`.
- `followed_404_is_not_found` (ancien agent) : enqueue 404 → `ApiResult.NotFound`.
- `followed_401_is_unauthorized` → `ApiResult.Unauthorized`.
- `followed_network_error_is_unreachable` (`SocketPolicy.DISCONNECT_AT_START`) → `ApiResult.Unreachable`.

- [ ] **Step 2 : RED** : `.\gradlew.bat :app:testDebugUnitTest --tests "fr.maison.reseau.DeviceIdPrefsTest" --tests "fr.maison.reseau.FollowedApiTest"` → échec de compilation (classes absentes).

- [ ] **Step 3 : implémenter** `DeviceId.kt` :
```kotlin
package fr.maison.reseau

import android.content.Context
import java.util.UUID

/** VAO-76 : identité stable de CET appareil, générée une fois et jamais partagée. */
class DeviceIdPrefs(private val store: StringStore) {
    fun id(): String = store.get(KEY)?.takeIf { it.isNotBlank() }
        ?: UUID.randomUUID().toString().also { store.put(KEY, it) }

    companion object {
        const val KEY = "device_id"
        fun from(context: Context): DeviceIdPrefs = DeviceIdPrefs(ThemePrefs.sharedStore(context))
    }
}
```
et dans `ApiClient.kt` : `FollowedResponse`, `FollowedSource`, méthodes `AgentApi.followed` / `putFollowed` (nouvel helper privé `put(path, body, serializer, ...)` construit avec `okhttp3.RequestBody` / `"application/json".toMediaType()`).

- [ ] **Step 4 : GREEN** : `.\gradlew.bat :app:testDebugUnitTest --console=plain` → toute la suite verte.

- [ ] **Step 5 : commit** `VAO-76 : app, identite d'appareil et client /followed tok:N`

---

### Task 5 : App — bouton de suivi dans le Détail (icône + libellé)

**Files:**
- Create: `android/app/src/main/java/fr/maison/reseau/FollowedModel.kt`, `android/app/src/main/java/fr/maison/reseau/FollowedViewModel.kt`
- Modify: `android/app/src/main/java/fr/maison/reseau/ui/EntityDetailScreen.kt` (bannière), `android/app/src/main/java/fr/maison/reseau/ui/Icons.kt` (Eye, EyeOff), `android/app/src/main/res/values/strings.xml`, `android/app/src/main/java/fr/maison/reseau/ui/MainNav.kt` (câblage)
- Test: `android/app/src/test/java/fr/maison/reseau/FollowedModelTest.kt` (nouveau), `android/app/src/test/java/fr/maison/reseau/FollowedViewModelTest.kt` (nouveau, modèle `StatsViewModelTest`)

**Interfaces:**
- Consumes: `FollowedSource`, `DeviceIdPrefs` (Task 4).
- Produces:
  - `data class FollowedUi(val ids: Set<String>?, val saving: Boolean = false, val failed: Boolean = false)` (`ids == null` : pas encore chargé)
  - `fun isFollowed(ui: FollowedUi, entityId: String): Boolean`
  - `fun toggled(ids: Set<String>, entityId: String): Set<String>`
  - `class FollowedViewModel(api: FollowedSource, deviceId: String) : ViewModel { val state: StateFlow<FollowedUi>; fun load(): Job; fun toggle(entityId: String): Job }`
  - `EntityDetailScreen(..., followed: FollowedViewModel)` affiche dans la bannière, à droite de la pastille d'entity_id, un bloc cliquable 48 dp min : icône (Eye/EyeOff) + libellé dessous (« Suivi » / « Non suivi » / « Non enregistré »), en `Column`.

- [ ] **Step 1 : tests qui échouent**

`FollowedModelTest` :
```kotlin
@Test fun toggled_adds_then_removes() {
    assertEquals(setOf("light.a"), toggled(emptySet(), "light.a"))
    assertEquals(emptySet<String>(), toggled(setOf("light.a"), "light.a"))
}
@Test fun is_followed_reads_the_set_and_false_when_not_loaded() {
    assertFalse(isFollowed(FollowedUi(null), "light.a"))
    assertTrue(isFollowed(FollowedUi(setOf("light.a")), "light.a"))
}
```

`FollowedViewModelTest` (fake `FollowedSource` + `runTest`, Dispatchers via les mêmes helpers que `StatsViewModelTest`) :
- `toggle_success_updates_the_selection`
- `toggle_failure_keeps_the_selection_and_sets_failed` (le PUT renvoie `ApiResult.Unreachable` → `ids` inchangés, `failed = true`)
- `toggle_is_ignored_while_saving`

- [ ] **Step 2 : RED** : `.\gradlew.bat :app:testDebugUnitTest --tests "fr.maison.reseau.FollowedModelTest" --tests "fr.maison.reseau.FollowedViewModelTest"` → échec de compilation.

- [ ] **Step 3 : implémenter** (modèle + VM) :

`FollowedViewModel.toggle` :
```kotlin
fun toggle(entityId: String): Job {
    val current = _state.value
    val ids = current.ids ?: return Job()  // pas chargé : rien à basculer
    if (current.saving) return Job()
    val next = toggled(ids, entityId)
    _state.value = current.copy(saving = true, failed = false)
    return viewModelScope.launch {
        val result = api.putFollowed(deviceId, next)
        _state.value = if (result is ApiResult.Ok) {
            FollowedUi(result.value.entityIds.toSet())
        } else {
            current.copy(saving = false, failed = true)  // sélection inchangée
        }
    }
}
```

UI : dans `EntityDetailScreen`, remplacer le `Box` de la pastille d'entity_id par un `Row` :
```kotlin
Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(/* pastille entity_id existante, inchangée */) { ... }
    val f by followed.state.collectAsStateWithLifecycle()
    FollowAction(ui = f, entityId = entity.entityId, onToggle = { followed.toggle(entity.entityId) })
}
```
`FollowAction` : `Column` cliquable (`Modifier.heightIn(min = 48.dp)`, `clickable(onClickLabel = …)`), icône 24 dp, libellé 11 sp ; état échec : teinte erreur + libellé « Non enregistré » et `onClick` renvoie « Réessayer » (re-tente le PUT de la sélection voulue : garder `pending: Set<String>?` dans le VM pour rejouer).

Strings à ajouter : `follow_on` « Suivi », `follow_off` « Non suivi », `follow_failed` « Non enregistré », `follow_retry` « Réessayer », `follow_a11y_off` « Suivre cette entité », `follow_a11y_on` « Ne plus suivre cette entité ».

Icônes : `AppIcons.Eye` et `AppIcons.EyeOff` via `outline(...)` (œil : ellipse en path + pupille ; œil barré : œil + segment diagonal). Exemple de paths : œil `M2.5 12C4.5 8 8 5.5 12 5.5S19.5 8 21.5 12C19.5 16 16 18.5 12 18.5S4.5 16 2.5 12z` + `M12 9.2a2.8 2.8 0 1 0 0 5.6a2.8 2.8 0 1 0 0-5.6` ; barré : les deux précédents + `M4 4 20 20`.

Câblage `MainNav` : créer une fois `FollowedViewModel` avec `key = "followed:$url:$token:${deviceId.id()}"`, `LaunchedEffect(vm) { vm.load() }`, la transmettre à `EntityDetailScreen`.

- [ ] **Step 4 : GREEN** : `.\gradlew.bat :app:testDebugUnitTest --console=plain` → verte.

- [ ] **Step 5 : parcours tablette** : détail d'une entité → suivre → l'icône passe à « Suivi » ; couper l'agent ou renommer le ticket (état d'échec) → « Non enregistré » + Réessayer ; captures `vao-76-tablette-*` dans `ui-captures/` (jamais commitées).

- [ ] **Step 6 : commit** `VAO-76 : app, bouton de suivi dans le detail d'entite tok:N`

---

### Task 6 : App — écran « Suivis » et ligne de l'Accueil

**Files:**
- Create: `android/app/src/main/java/fr/maison/reseau/ui/SuivisModel.kt`, `android/app/src/main/java/fr/maison/reseau/ui/SuivisScreen.kt`
- Modify: `android/app/src/main/java/fr/maison/reseau/ui/MainNav.kt` (`Screen.Followed`, `back`, `go`, accueil), `android/app/src/main/java/fr/maison/reseau/ui/HomeScreen.kt` (ligne), `strings.xml`
- Test: `android/app/src/test/java/fr/maison/reseau/ui/SuivisModelTest.kt` (nouveau)

**Interfaces:**
- Consumes: `EntityRow`, `groupRows`, `isUnavailable`, `FollowedViewModel`, `EntityListViewModel`.
- Produces:
  - `data class SuivisCounts(val total: Int, val online: Int, val offline: Int)`
  - `fun suivisCounts(rows: List<EntityRow>, ids: Set<String>): SuivisCounts`
  - `fun suivisGroups(rows: List<EntityRow>, ids: Set<String>, devicesKnown: Boolean): List<EntityGroup>` (= `groupRows(rows.filter { it.entity.entityId in ids }, devicesKnown)`)
  - `SuivisScreen(rows, devicesKnown, ids, onOpenEntity, onBrowseEntities, onBack, onOpenSettings)`
  - `Screen.Followed` ; `back(Screen.Followed) = Screen.Home`.

- [ ] **Step 1 : test qui échoue**
```kotlin
@Test fun counts_only_followed_rows() {
    val rows = listOf(row("light.a", down = false), row("light.b", down = true), row("light.c", down = false))
    assertEquals(SuivisCounts(2, 1, 1), suivisCounts(rows, setOf("light.a", "light.b")))
}
@Test fun groups_reuse_device_grouping() { … }  // 2 entités suivies du même appareil → 1 groupe
```
(`row(...)` : helper de test construisant `EntityRow` comme dans `EntityModelTest`.)

- [ ] **Step 2 : RED** : `.\gradlew.bat :app:testDebugUnitTest --tests "fr.maison.reseau.ui.SuivisModelTest"` → échec.

- [ ] **Step 3 : implémenter** modèle + écran (liste groupée par appareil, lignes `ListRow` ouvrant le Détail, état vide « Aucune entité suivie » + bouton « Parcourir les entités ») + ligne d'Accueil « Suivis » (pastille : grise si 0 ou agent injoignable, rouge si un indisponible, verte sinon ; sous-titre `n en ligne · m hors ligne`) qui ouvre `Screen.Followed`.

- [ ] **Step 4 : GREEN** : `.\gradlew.bat :app:testDebugUnitTest --console=plain`.

- [ ] **Step 5 : parcours tablette** : ligne Suivis vide au premier lancement → « Parcourir les entités » → suivre 2 entités → elles apparaissent groupées par appareil ; captures `vao-76-tablette-suivis*`.

- [ ] **Step 6 : commit** `VAO-76 : app, ecran Suivis et ligne d'accueil tok:N`

---

### Task 7 : App — groupe « Appareils » de Statistiques filtré + documentation

**Files:**
- Modify: `android/app/src/main/java/fr/maison/reseau/ui/StatsGrouping.kt` (fonction pure), `android/app/src/main/java/fr/maison/reseau/ui/StatsScreen.kt` (paramètre + usage), `android/app/src/main/java/fr/maison/reseau/ui/MainNav.kt` (calcul des appareils suivis), `doc/superpowers/specs/app-v3-design.md`, `doc/superpowers/plan/vao-76-plan.md` (cocher, ajouter les écarts)
- Test: `android/app/src/test/java/fr/maison/reseau/ui/StatsFollowedTest.kt` (nouveau)

**Interfaces:**
- Consumes: `StatsGroups`, `groupStatsComponents`, `EntityRow`, `FollowedUi`.
- Produces:
  - `fun filterStatsDevices(devices: List<ComponentStats>, followedDeviceIds: Set<String>): List<ComponentStats>` (garde `id in followedDeviceIds`) ;
  - `StatsScreen(..., followedDeviceIds: Set<String>? = null)` : `null` = pas de filtre (ancien comportement) ; sinon filtre le groupe Appareils.
  - Dans `MainNav` : `followedDeviceIds = rows.filter { it.entity.entityId in followedIds }.mapNotNull { it.entity.deviceId }.toSet()` + les ids `meross:<entity>` des entités suivies (l'id de composant Meross est l'entité principale : garder `meross:<entityId>` si `entityId` suivi).

- [ ] **Step 1 : test qui échoue**
```kotlin
@Test fun devices_group_keeps_only_followed_ones() {
    val devices = listOf(comp("ha:d1"), comp("ha:d2"), comp("meross:switch.a"))
    assertEquals(listOf("ha:d1", "meross:switch.a"),
        filterStatsDevices(devices, setOf("ha:d1", "meross:switch.a")).map { it.id })
}
@Test fun empty_followed_hides_every_device() {
    assertEquals(emptyList<ComponentStats>(), filterStatsDevices(listOf(comp("ha:d1")), emptySet()))
}
```

- [ ] **Step 2 : RED** : `.\gradlew.bat :app:testDebugUnitTest --tests "fr.maison.reseau.ui.StatsFollowedTest"`.

- [ ] **Step 3 : implémenter** + mettre à jour la spec (`app-v3-design.md` : section Suivis, contrat `/followed`, règle lecture seule remplacée) et cocher ce plan.

- [ ] **Step 4 : GREEN** : `.\gradlew.bat :app:testDebugUnitTest --console=plain`.

- [ ] **Step 5 : commit** `VAO-76 : app, groupe Appareils des statistiques filtre sur les suivis tok:N`

---

## Hors périmètre (points ouverts de VAO-76, à décider plus tard)

- Marqueur œil et puce « Suivies » dans la liste Entités (maquette v3, non inclus ici : risque de toucher les tests existants des puces).
- Suppression de l'ancien écran « Appareils suivis » (`DevicesScreen`/`DevicesModel`) devenu sans entrée : il reste en place pour ne pas toucher ses tests existants.
- États d'échec persistants (retry automatique en boucle) : le bouton « Réessayer » manuel suffit.

## État d'exécution (17/12/2026)

Plan exécuté en session (méthode directe), 7 tâches commitées VAO-76 sur la branche aoboo/vao-76-permettre-de-selectionner-des-appareils-a.

Règles prises en cours d'exécution (le plan ci-dessus garde le texte initial) :
- **Stockage en kv** (clé ollowed:<device_id>) au lieu d'une table ollowed_entities v6 : 	est_schema_documented.py (immuable) compare la liste exacte des tables de la base.
- **set_followed(device_id, entity_ids)** sans paramètre 
ow (aucun horodatage utile en kv).
- **Union vide = aucun filtre** (comportement historique) : les tests existants de 	est_cycle.py (immuables) attendent l'enregistrement complet sans sélection. Après la revue finale : la distinction se fait sur l'existence d'une clé (`Store.followed_devices()`), pas sur l'union ; `PUT []` arrête donc la collecte, et une réponse HA vide ne purge jamais les sélections. L'app affiche « Suivis » vide par défaut.
- **Purge sur la liste HA brute** (pas parse_states) : une entité exclue par configuration ne doit pas être purgée.
- **Libellé d'échec « Échec »** (décision utilisateur du 17/12), maquette v3 mise à jour.
