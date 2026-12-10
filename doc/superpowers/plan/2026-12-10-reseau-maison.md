# Suivi du réseau maison : plan de réalisation

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal :** un agent Windows qui surveille la Freebox, Home Assistant et les appareils Tapo, enregistre l'historique et alerte via ntfy, plus une application Android en lecture seule qui affiche l'état et les entités de Home Assistant à travers le VPN.

**Architecture :** un dépôt `reseau-maison/` à créer, en deux parties. `agent/` (Python) collecte chaque minute, écrit dans SQLite, suit l'état de Home Assistant pour l'alerte et sert une API JSON protégée par jeton sur le réseau local. `android/` (Kotlin) interroge cette API.

**Tech Stack :** Python 3.12, FastAPI, httpx, pytest, SQLite (module standard), NSSM pour le service Windows. Kotlin, Jetpack Compose, OkHttp, kotlinx.serialization, JUnit, MockWebServer, Android min SDK 26 (choix du plan).

**Spec :** [Application Android de suivi du réseau maison : conception](https://claude.ai/artifact/JcMPxNVM3YFmTe6sDcjsvf)

## Global Constraints

- Lecture seule : aucun endpoint ni écran ne modifie Home Assistant, la Freebox ou un appareil.
- Collecte toutes les 60 s, horodatages en UTC (ISO 8601).
- Home Assistant est « hors ligne » après 3 contrôles ratés d'affilée. L'alerte part quand 60 min se sont écoulées depuis le premier échec. Un seul message de retour, aucun rappel entre les deux.
- Données de plus de 5 min grisées dans l'application.
- L'API n'écoute que sur l'adresse LAN du PC (`bind_host`) et exige `Authorization: Bearer <jeton>`.
- Seul le jeton de l'agent, saisi par l'utilisateur, est dans l'application. Le jeton Home Assistant, l'accès Freebox et le canal ntfy restent dans la config de l'agent.
- Canal ntfy : nom aléatoire secret, serveur `https://ntfy.sh` par défaut, configurable.
- Base SQLite : une ligne par contrôle de composant. « Deux mois » = 60 jours (choix du plan), purge chaque nuit. Pas d'historique d'entités.
- La liste des entités est chargée à l'ouverture de la fenêtre de détail, pas au rafraîchissement de l'écran principal.

## Review Focus

1. Redémarrage de l'agent pendant une panne : le chronomètre de 60 min survit (état stocké en base), sans alerte en double ni remise à zéro (Task 3).
2. ntfy injoignable au moment d'alerter : l'alerte est retentée au cycle suivant jusqu'au succès, puis une seule fois (Task 3).
3. Session Freebox expirée : reconnexion automatique, la Freebox n'est pas déclarée hors ligne pour cela (Task 2).
4. Entités sans unité ni nom, attributs nuls ou imbriqués, liste vide : réponse 200 valide et aucun plantage de l'application (Tasks 4 et 8).
5. Jeton absent ou faux : 401, et l'application distingue « jeton refusé » de « agent injoignable » (Tasks 4 et 6).

---

### Task 1 : Modèles, base SQLite et purge

**Files :**

- Create : `agent/pyproject.toml`, `agent/src/reseau_agent/models.py`, `agent/src/reseau_agent/store.py`
- Test : `agent/tests/conftest.py` (helper `check(component, at)` qui fabrique un `CheckResult`), `agent/tests/test_store.py`

**Interfaces :**

- Produces :

```python
@dataclass(frozen=True)
class CheckResult:
    component: str  # "freebox" | "home_assistant" | "tapo" | "agent"
    ok: bool
    detail: str | None
    metrics: dict[str, float | int]
    checked_at: datetime  # UTC

class Store:
    def __init__(self, path: str) -> None  # crée le schéma
    def record(self, results: list[CheckResult]) -> None
    def latest(self) -> dict[str, CheckResult]  # dernier contrôle par composant
    def purge_older_than(self, cutoff: datetime) -> int  # lignes supprimées
    def get_kv(self, key: str) -> str | None
    def set_kv(self, key: str, value: str) -> None
```

- [ ] **Étape 1 : écrire les tests en échec** : `test_record_and_latest_returns_most_recent_per_component`, `test_purge_on_empty_database_returns_zero`, `test_kv_roundtrip`, et :

```python
def test_purge_deletes_only_rows_older_than_cutoff(tmp_path):
    store = Store(str(tmp_path / "t.db"))
    now = datetime(2026, 12, 10, tzinfo=timezone.utc)
    store.record([check("freebox", now - timedelta(days=61)), check("freebox", now - timedelta(days=1))])
    assert store.purge_older_than(now - timedelta(days=60)) == 1
    assert store.latest()["freebox"].checked_at == now - timedelta(days=1)
```

- [ ] **Étape 2 : lancer** `pytest agent/tests/test_store.py -v`, attendu : FAIL (module absent).
- [ ] **Étape 3 : implémenter** `CheckResult` et `Store` avec les signatures ci-dessus. Tables `checks(component, ok, detail, metrics_json, checked_at)` indexée sur `checked_at`, et `kv(key, value)`.
- [ ] **Étape 4 : lancer** les mêmes tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git add agent && git commit -m "feat(agent): store sqlite et purge"`

### Task 2 : Collecteurs Home Assistant, Freebox et Tapo

**Files :**

- Create : `agent/src/reseau_agent/collectors/home_assistant.py`, `freebox.py`, `tapo.py`
- Test : `agent/tests/test_collectors.py` (httpx `MockTransport`)

**Interfaces :**

- Consumes : `CheckResult`.
- Produces :

```python
class HaUnreachable(Exception): ...

class HomeAssistantClient:
    def __init__(self, base_url: str, token: str, http: httpx.AsyncClient) -> None
    async def fetch_states(self) -> list[dict]  # GET /api/states, lève HaUnreachable
    async def check(self, now: datetime) -> CheckResult  # ok=False, detail="injoignable" si erreur ; metrics: entities

class FreeboxCollector:
    def __init__(self, host: str, app_id: str, app_token: str, http: httpx.AsyncClient) -> None
    async def check(self, now: datetime) -> CheckResult  # metrics: down_mbps, up_mbps

def tapo_check(states: list[dict], entity_ids: list[str], now: datetime) -> CheckResult
    # metrics: online, total ; ok = (online == total) ; detail = "7/8 en ligne"
```

- [ ] **Étape 1 : tests en échec** : `test_tapo_check_counts_unavailable_and_unknown_as_offline`, `test_tapo_check_missing_entity_counts_offline`, `test_ha_check_not_ok_on_connection_error`, `test_ha_check_not_ok_on_401`, et pour la Freebox `test_freebox_relogs_in_after_auth_required` : le mock répond `{"success": false, "error_code": "auth_required"}` à la première lecture de `connection/`, accepte le login suivant, et le `check` retourne `ok=True` avec `down_mbps` converti depuis des octets/s (× 8 / 1e6).
- [ ] **Étape 2 : lancer** `pytest agent/tests/test_collectors.py -v`, attendu : FAIL.
- [ ] **Étape 3 : implémenter.** Freebox : lire la version d'API via `/api_version`, se connecter par défi/HMAC-SHA1 avec le jeton d'application (documentation Freebox OS), lire `connection/` pour `rate_down` et `rate_up`, se reconnecter une fois sur `auth_required`. Les entités Tapo viennent d'une liste `tapo_entities` de la config.
- [ ] **Étape 4 : lancer** les tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git commit -am "feat(agent): collecteurs ha freebox tapo"`

### Task 3 : Suivi d'alerte et envoi ntfy

**Files :**

- Create : `agent/src/reseau_agent/alerts.py`, `notify.py`
- Test : `agent/tests/test_alerts.py`

**Interfaces :**

- Consumes : `Store.get_kv`, `Store.set_kv`.
- Produces :

```python
@dataclass(frozen=True)
class Alert:
    kind: Literal["down", "recovered"]
    since: datetime  # premier échec de la série

class AlertTracker:
    def __init__(self, store: Store, failures_to_down: int = 3,
                 alert_after: timedelta = timedelta(minutes=60)) -> None  # recharge l'état depuis kv "alert_state"
    def update(self, now: datetime, ha_ok: bool) -> Alert | None  # renvoie la même alerte à chaque appel tant que confirm_sent n'est pas appelé
    def confirm_sent(self, alert: Alert) -> None

class NtfyNotifier:
    def __init__(self, server_url: str, topic: str, http: httpx.AsyncClient) -> None
    async def send(self, title: str, message: str) -> bool  # False sur erreur réseau, ne lève pas
```

- [ ] **Étape 1 : tests en échec :**

```python
def test_one_down_alert_at_60_minutes_then_silence_after_confirm(tmp_path):
    t0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)
    tracker = AlertTracker(Store(str(tmp_path / "t.db")))
    assert all(tracker.update(t0 + timedelta(minutes=m), ha_ok=False) is None for m in range(60))
    alert = tracker.update(t0 + timedelta(minutes=60), ha_ok=False)
    assert alert == Alert("down", since=t0)
    tracker.confirm_sent(alert)
    assert all(tracker.update(t0 + timedelta(minutes=m), ha_ok=False) is None for m in range(61, 120))
```

Ajouter : `test_unconfirmed_alert_is_returned_again_next_cycle`, `test_recovered_alert_only_after_a_confirmed_down_alert`, `test_short_outage_resets_and_never_alerts` (retour à `ok` à la minute 30, nouvel échec seulement à la minute 70, aucune alerte), `test_state_survives_restart` (un nouveau `AlertTracker` sur la même base continue le chronomètre), `test_ntfy_send_returns_false_on_network_error`.

- [ ] **Étape 2 : lancer** `pytest agent/tests/test_alerts.py -v`, attendu : FAIL.
- [ ] **Étape 3 : implémenter.** Série d'échecs et heure du premier échec sérialisées en JSON dans kv `alert_state` à chaque `update`. `NtfyNotifier` fait un POST texte sur `<server>/<topic>` avec l'en-tête `Title`.
- [ ] **Étape 4 : lancer** les tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git commit -am "feat(agent): suivi d'alerte et ntfy"`

### Task 4 : API de l'agent

**Files :**

- Create : `agent/src/reseau_agent/api.py`
- Test : `agent/tests/test_api.py` (`fastapi.testclient`)

**Interfaces :**

- Consumes : `CheckResult`, `HaUnreachable`.
- Produces :

```python
LABELS = {"freebox": "Freebox", "home_assistant": "Home Assistant", "tapo": "Wifi Tapo", "agent": "Agent (PC)"}

def normalize_entity(raw: dict) -> dict
    # {"entity_id", "domain", "state", "friendly_name": str|None, "unit": str|None,
    #  "last_changed": ISO, "attributes": dict}

def create_app(token: str,
               get_latest: Callable[[], dict[str, CheckResult]],
               get_states: Callable[[], Awaitable[list[dict]]]) -> FastAPI
    # GET /status   -> {"generated_at": ISO, "components": [{"id", "label", "ok", "detail", "metrics", "checked_at"}]}
    # GET /entities -> {"generated_at": ISO, "entities": [normalize_entity(...)]}
```

- [ ] **Étape 1 : tests en échec** : `test_status_and_entities_require_token` (sans en-tête ou avec jeton faux : 401), `test_status_shape_lists_components_with_labels`, `test_entities_handles_missing_unit_name_and_nested_attributes`, `test_entities_empty_list_returns_empty_array`, `test_entities_returns_503_with_error_body_when_ha_unreachable` (corps `{"error": "home_assistant_unreachable"}`).
- [ ] **Étape 2 : lancer** `pytest agent/tests/test_api.py -v`, attendu : FAIL.
- [ ] **Étape 3 : implémenter** `normalize_entity` (domaine = partie avant le point de `entity_id`) et `create_app`, avec une dépendance de vérification du jeton commune aux deux routes.
- [ ] **Étape 4 : lancer** les tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git commit -am "feat(agent): api status et entities"`

### Task 5 : Cycle de collecte, purge nocturne et service Windows

**Files :**

- Create : `agent/src/reseau_agent/config.py`, `main.py`, `agent/config.example.toml`, `agent/scripts/install_service.ps1`, `agent/README.md`
- Test : `agent/tests/test_cycle.py`

**Interfaces :**

- Consumes : tout ce qui précède.
- Produces :

```python
@dataclass(frozen=True)
class Config:  # chargé depuis config.toml
    bind_host: str; port: int; api_token: str
    ha_url: str; ha_token: str; tapo_entities: list[str]
    freebox_host: str; freebox_app_id: str; freebox_app_token: str
    ntfy_server: str; ntfy_topic: str
    alert_after_minutes: int = 60; keep_days: int = 60

@dataclass
class Deps:
    store: Store; ha: HomeAssistantClient; freebox: FreeboxCollector
    tracker: AlertTracker; notifier: NtfyNotifier; tapo_entities: list[str]

async def run_cycle(deps: Deps, now: datetime) -> None
    # collecte HA, Freebox, Tapo + composant "agent" (ok=True), record, tracker.update,
    # envoi ntfy si alerte, confirm_sent seulement si send() renvoie True
async def purge_loop(store: Store, keep_days: int) -> None  # chaque nuit à 03:00 heure locale
```

- [ ] **Étape 1 : tests en échec** avec des faux collecteurs et un faux notifieur : `test_run_cycle_records_four_components`, `test_run_cycle_sends_down_alert_once_after_threshold`, `test_run_cycle_keeps_alert_pending_when_ntfy_fails`.
- [ ] **Étape 2 : lancer** `pytest agent/tests/test_cycle.py -v`, attendu : FAIL.
- [ ] **Étape 3 : implémenter** `Config`, `run_cycle`, `purge_loop` et le point d'entrée (uvicorn sur `bind_host:port`, boucle de 60 s, purge en tâche de fond). Le script PowerShell installe le service avec NSSM. Le README décrit : génération du jeton et du canal ntfy (`python -c "import secrets; print(secrets.token_urlsafe(16))"`), autorisation initiale de l'application sur la Freebox (validation sur la box), règle de pare-feu Windows limitée au LAN et au sous-réseau du VPN.
- [ ] **Étape 4 : lancer** `pytest agent -v`, attendu : tous PASS. Puis démarrer le service et vérifier : `curl -H "Authorization: Bearer <jeton>" http://<ip-pc>:<port>/status` renvoie 4 composants.
- [ ] **Étape 5 : commit** `git add agent && git commit -m "feat(agent): cycle, purge nocturne, service windows"`

### Task 6 : Application Android : socle, client API et réglages

**Files :**

- Create : projet `android/` (Compose, min SDK 26), `app/src/main/java/.../ApiClient.kt`, `Settings.kt`
- Test : `app/src/test/java/.../ApiClientTest.kt` (MockWebServer)

**Interfaces :**

- Produces :

```kotlin
@Serializable data class ComponentStatus(val id: String, val label: String, val ok: Boolean,
    val detail: String?, val metrics: Map<String, Double>, @SerialName("checked_at") val checkedAt: String)
@Serializable data class StatusResponse(@SerialName("generated_at") val generatedAt: String,
    val components: List<ComponentStatus>)
@Serializable data class Entity(@SerialName("entity_id") val entityId: String, val domain: String,
    val state: String, @SerialName("friendly_name") val friendlyName: String?, val unit: String?,
    @SerialName("last_changed") val lastChanged: String, val attributes: JsonObject)

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data object Unreachable : ApiResult<Nothing>
    data object Unauthorized : ApiResult<Nothing>
}
class AgentApi(baseUrl: String, token: String, client: OkHttpClient) {
    suspend fun status(): ApiResult<StatusResponse>
    suspend fun entities(): ApiResult<List<Entity>>  // 503 -> Unreachable
}
class SettingsStore(context: Context) { var baseUrl: String; var token: String }  // EncryptedSharedPreferences
```

- [ ] **Étape 1 : tests en échec** : `status_200_is_parsed`, `status_401_returns_Unauthorized`, `connection_refused_returns_Unreachable`, `timeout_returns_Unreachable` (délai du client : 5 s), `entities_with_null_unit_and_name_are_parsed`, `entities_503_returns_Unreachable`.
- [ ] **Étape 2 : lancer** `./gradlew testDebugUnitTest`, attendu : FAIL.
- [ ] **Étape 3 : implémenter** `AgentApi` et `SettingsStore`, plus un écran de réglages (URL de l'agent et jeton).
- [ ] **Étape 4 : lancer** `./gradlew testDebugUnitTest`, attendu : PASS.
- [ ] **Étape 5 : commit** `git add android && git commit -m "feat(android): client api et réglages"`

### Task 7 : Écran principal

**Files :**

- Create : `MainViewModel.kt`, `MainScreen.kt`, `Staleness.kt`
- Test : `MainViewModelTest.kt`, `StalenessTest.kt`

**Interfaces :**

- Consumes : `AgentApi`, `ApiResult`, `StatusResponse`.
- Produces :

```kotlin
fun isStale(checkedAt: Instant, now: Instant): Boolean  // vrai si plus de 5 min
sealed interface MainUiState {
    data object Loading : MainUiState
    data class Data(val status: StatusResponse) : MainUiState
    data class Unreachable(val lastKnown: StatusResponse?) : MainUiState
    data object Unauthorized : MainUiState
}
class MainViewModel(api: AgentApi, clock: Clock) { val state: StateFlow<MainUiState>; fun refresh() }
```

- [ ] **Étape 1 : tests en échec** : `isStale_false_at_exactly_5_minutes`, `isStale_true_at_5_minutes_1_second`, `refresh_maps_Unreachable_to_Unreachable_state`, `refresh_maps_Unauthorized_to_its_own_state`.
- [ ] **Étape 2 : lancer** les tests, attendu : FAIL.
- [ ] **Étape 3 : implémenter.** Une ligne par composant (pastille verte ou rouge, `detail`, débits pour la Freebox), lignes grisées avec l'heure quand `isStale`, bandeau « VPN coupé ou agent injoignable » en `Unreachable` (dernières données grisées, jamais affichées comme OK), message « jeton refusé » en `Unauthorized`, rafraîchissement toutes les 30 s à l'écran. Un toucher sur la ligne `home_assistant` ouvre la fenêtre de détail.
- [ ] **Étape 4 : lancer** les tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git commit -am "feat(android): écran principal"`

### Task 8 : Fenêtre de détail des entités

**Files :**

- Create : `EntityListScreen.kt`, `EntityDetailScreen.kt`, `EntityModel.kt`
- Test : `EntityModelTest.kt`

**Interfaces :**

- Consumes : `AgentApi.entities`, `Entity`.
- Produces :

```kotlin
fun groupByDomain(entities: List<Entity>): Map<String, List<Entity>>  // domaines triés, entités triées par displayName
fun filterEntities(entities: List<Entity>, query: String): List<Entity>  // entityId ou friendlyName, sans casse
fun displayName(e: Entity): String   // friendlyName ?: entityId
fun displayState(e: Entity): String  // "21.5 °C" ou l'état seul si unit == null
```

- [ ] **Étape 1 : tests en échec** : `group_by_domain_sorts_domains_and_names`, `filter_matches_entity_id_and_friendly_name_ignoring_case`, `filter_blank_query_returns_all`, `entity_without_name_or_unit_falls_back_to_id_and_bare_state`, `group_by_domain_on_empty_list_is_empty`.
- [ ] **Étape 2 : lancer** les tests, attendu : FAIL.
- [ ] **Étape 3 : implémenter** les quatre fonctions, puis les écrans : liste groupée avec champ de recherche, charge `entities()` à l'ouverture seulement. Le détail montre état avec unité, heure du dernier changement et attributs en paires clé/valeur, y compris les valeurs imbriquées. Erreurs `Unreachable` et `Unauthorized` traitées comme à l'écran principal.
- [ ] **Étape 4 : lancer** les tests, attendu : PASS.
- [ ] **Étape 5 : commit** `git commit -am "feat(android): fenêtre de détail des entités"`

### Task 9 : APK, installation et essai de bout en bout

**Files :**

- Modify : `android/app/build.gradle.kts`
- Create : `android/README.md`

* [ ] **Étape 1 : construire** `./gradlew assembleDebug`, attendu : `app/build/outputs/apk/debug/app-debug.apk` existe. L'APK signé avec la clé de debug suffit pour un usage personnel (choix du plan).
* [ ] **Étape 2 : installer** sur le téléphone (`adb install -r app-debug.apk` ou copie du fichier), installer aussi l'application ntfy et s'abonner au canal de la config de l'agent.
* [ ] **Étape 3 : essai hors du wifi maison, VPN actif** : l'écran principal montre les 4 composants, la fenêtre de détail liste les entités et la recherche fonctionne. VPN coupé : le bandeau « injoignable » apparaît.
* [ ] **Étape 4 : essai de l'alerte** : mettre `alert_after_minutes = 2` dans la config, invalider temporairement le jeton Home Assistant de l'agent, attendre environ 5 minutes : une notification « hors ligne » arrive via ntfy. Rétablir le jeton : une seule notification « de nouveau en ligne » arrive. Remettre `alert_after_minutes = 60`.
* [ ] **Étape 5 : commit** `git add android && git commit -m "docs(android): build et installation"`
