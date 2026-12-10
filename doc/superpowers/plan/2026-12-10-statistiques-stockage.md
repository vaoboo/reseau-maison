# Statistiques de disponibilité : plan de réalisation (agent)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

## Vérifié sur le code v1 (dépôt vaoboo/reseau-maison, commit e12fb6e)

Ces points prévalent sur toute hypothèse de nom ou de signature écrite plus bas dans ce plan.

- **Dossiers de documentation.** Le dépôt utilise `doc/superpowers/specs/` et `doc/superpowers/plan/` (sans « s » final ni « docs »). Les trois documents v2 vont dans ces dossiers, par exemple `doc/superpowers/plan/2026-12-10-statistiques-stockage.md`.
- **Table `checks` v1.** Colonnes : `id` INTEGER PK AUTOINCREMENT, `component` TEXT, `ok` INTEGER, `detail` TEXT, `metrics_json` TEXT, `checked_at` TEXT. Index `idx_checks_checked_at` et `idx_checks_component_checked_at`. Les dates y sont au format `AAAA-MM-JJThh:mm:ss.ffffff+00:00` (microsecondes), différent du format v2 `…Z` : la migration (modèle de données validé) convertit chaque date au format `…Z` et recalcule les intervalles à partir de `checks`, qui reste intacte. Les lignes du composant `agent`, toujours `ok`, servent à déduire les périodes d'observation (trou de plus de 3 minutes = arrêt) ; `metrics_json` de la Freebox fournit `down_mbps` et `up_mbps` pour les échantillons de vitesse (pas de débit de ligne dans l'historique v1).
- **`Store` v1.** `Store(path)` exécute `executescript(_SCHEMA)` sans jamais fixer `user_version` (il vaut 0 sur une base v1, et non 1) ni `PRAGMA foreign_keys`. Méthodes : `record(results)`, `latest()`, `purge_older_than(cutoff)`, `get_kv`, `set_kv`. La tâche 1 ajoute `user_version` et `foreign_keys = ON` ; la tâche 2 remplace `record`/`latest`, et la tâche 6 remplace `purge_older_than`. Les tests `test_store.py` (record, latest, purge, kv, index) sont à adapter, pas à supprimer. `kv` et `AlertTracker(store, alert_after=...)` ne changent pas.
- **Modèle de collecte.** `CheckResult(component, ok, detail, metrics, checked_at)` est un dataclass figé. Composants : `freebox`, `home_assistant`, `tapo`, `agent`. Le composant `agent` renvoie toujours `ok=True` : il ne produit jamais de coupure, les arrêts de l'agent sont couverts par `observation_periods`.
- **Freebox.** `FreeboxCollector.check(now)` lit `/connection/` et renvoie `metrics = {"down_mbps", "up_mbps"}` calculés par `rate_down * 8 / 1e6` (débit instantané, octets/s). Le débit de la ligne (`bandwidth_down`, `bandwidth_up`, en bits/s) n'est pas lu. Tâche 4 : les lire avec `.get` (un champ absent ne doit pas passer la Freebox en panne, alors que le code actuel traite toute `KeyError` comme « injoignable »), et ajouter `line_down_mbps`, `line_up_mbps` aux métriques. Les colonnes `rate_*` de `speed_samples` viennent de `down_mbps`/`up_mbps`. Les champs `bandwidth_down` et `bandwidth_up` de `/connection/` sont ceux de la documentation de l'API Freebox : l'essai de bout en bout se faisant avec un faux serveur, ils restent à confirmer sur la box réelle (absents, le débit de ligne est simplement vide).
- **Home Assistant.** `HomeAssistantClient.check(now)` renseigne `last_states` (liste de dicts `entity_id`, `state`, `attributes`) ou `None` si injoignable. `normalize_entity` (domaine, `friendly_name`) vivait dans `api.py` : il a été déplacé dans `entities.py` (seule implémentation, `api.py` l'importe). Une entité est « coupée » seulement si son état vaut exactement `unavailable` (la définition de `tapo.py`, `{unavailable, unknown}`, ne vaut que pour le composant Tapo).
- **Cycle.** `Deps` est un dataclass à six champs positionnels (`store, ha, freebox, tracker, notifier, tapo_entities`) et `test_cycle.py::make_deps` l'appelle en positionnel : tout nouveau champ prend une valeur par défaut. `run_cycle(deps, now)` appelle `store.record([...])` puis `tracker.update`. `purge_loop(store, keep_days)` dort jusqu'à 03:00 en heure locale du PC (`datetime.now()` naïf) et appelle `purge_older_than`.
- **Configuration.** `Config` est un dataclass figé construit par `Config(**data)` : une clé inconnue du TOML lève `ValueError`. `entity_exclude` et `timezone` s'ajoutent donc comme champs avec valeur par défaut, avec validation dans `_validate_types` ; `keep_days` passe de 60 à 65 (défaut et `config.example.toml`).
- **API.** `create_app(token, get_latest, get_states)` : la tâche 8 ajoute un quatrième paramètre pour le service de statistiques (avec valeur par défaut, pour ne pas casser `test_api.py`). Authentification : `Authorization: Bearer <jeton>`, réponse 401 `{"error": "unauthorized"}`.

## Écarts constatés à la réalisation

Rulings du contrôleur (S1 à S14) et constats des tâches 1 à 9. Le modèle de données fait foi ; ces points sont reportés dans la conception et le modèle.

- **S1/S10 : secrets.** Aucun `config.toml` ni jeton réel n'est lu. L'essai de bout en bout (Task 9) tourne sur une copie de la base v1 (API de sauvegarde `sqlite3`, source en lecture seule), avec une configuration factice, un faux serveur Home Assistant local et une Freebox et un ntfy injoignables. Le service Windows n'est ni arrêté ni redémarré : sa mise à niveau reste à faire par la personne.
- **S3 : commits.** `git add <chemins> && git commit -m ...`, jamais `-am` (les nouveaux fichiers seraient omis) ; le dossier est `doc`, non `docs`.
- **S4 : entité en coupure.** État `unavailable` seulement ; `unknown` n'en est pas une.
- **S5 : normalisation des entités.** Une seule implémentation, dans `entities.py`.
- **S6 : `user_version`.** La v1 ne le fixait pas : il vaut 0. `ensure_schema` migre dès que la table `checks` existe et que `user_version` < 2 ; une base neuve (sans `checks`) reçoit directement le schéma v2. Le SQL du modèle (sans `IF NOT EXISTS`, avec l'insertion dans `components`) ne s'exécute que si `user_version` < 2, dans la même transaction que la migration ; `kv` est créée avec `IF NOT EXISTS`.
- **S7/S7b : veille et horloge pendant l'exécution.** La règle de redémarrage s'applique aussi pendant une exécution : si `last_seen_at` de la période courante date de plus de 3 minutes (veille ou hibernation du PC), ou est postérieur à `now` (horloge reculée), la période est fermée à `last_seen_at`, les coupures ouvertes (composants et entités) sont fermées en `agent_stopped` à `MAX(started_at, MIN(last_seen_at, now))`, et une nouvelle période s'ouvre à `now` avant l'écriture du cycle. Sans période, `record_cycle` en ouvre une. `last_seen_at` vaut `now` sans `MAX`. Coût : une correction d'horloge scinde une période.
- **S8 : fuseau horaire.** `zoneinfo` exige le paquet `tzdata` sous Windows : il est ajouté aux dépendances d'exécution de l'agent.
- **S9 : composants des statistiques.** `/stats/components` liste `freebox`, `home_assistant` et `tapo`, jamais `agent` ; `/stats/box` reprend la disponibilité de la Freebox et ajoute les vitesses. Les libellés viennent de la table `components`.
- **S11 : paramètres.** `days` : entier >= 1 (sinon 422), 60 par défaut, plafonné à `keep_days` ; la réponse porte la valeur effective. `limit` : 500 par défaut, 1000 au plus (au-delà : 422). `offset` >= 0. Sans service de statistiques : 503 `{"error": "stats_unavailable"}` ; entité inconnue : 404 `{"error": "entity_not_found"}`.
- **S12 : horodatages.** Tout ce qu'écrit le code v2 passe par `timeutil.to_iso` (UTC, secondes, `Z`) ; les microsecondes sont tronquées. `/status` garde l'ISO 8601 avec décalage de la v1.
- **S13 : sémantique des statistiques.** Fenêtre = [maintenant - `days`, maintenant]. Temps observé d'une période = [`started_at`, `last_seen_at`], sauf la dernière qui va jusqu'à maintenant si l'écart est d'au plus 3 minutes. Fin effective d'une coupure = `ended_at` ou maintenant. `total_downtime_s` et `longest_outage_s` portent sur coupure ∩ fenêtre ∩ temps observé ; `outage_count` compte les coupures qui chevauchent la fenêtre (les fermetures `agent_stopped` de durée nulle sont exclues). Disponibilité nulle (`null`) si aucun temps observé. Série par jour : chaque date `Europe/Paris` touchée par la fenêtre, par ordre croissant, `null` sans temps observé. Temps observé d'une entité = temps observé ∩ [`first_seen_at`, `last_seen_at` prolongé jusqu'à maintenant] moins les coupures de `home_assistant`. Pourcentages arrondis à 3 décimales, vitesses à 2, durées en secondes entières. Entités triées par disponibilité croissante (`null` en dernier, puis `entity_id`) ; `currently_down` = coupure ouverte.
- **Noms Freebox.** Débit de ligne lu dans `bandwidth_down` / `bandwidth_up` (bits/s, via `.get`) ; à confirmer sur la box réelle.
- **Essai de bout en bout (Task 9, 10 décembre 2026).** Copie de la base v1 (932 lignes de `checks`, `user_version` 0) : après 3 cycles, `user_version` = 2, `current_status` = 4 lignes, `observation_periods` >= 1, `checks` intacte, `/stats/components` renvoie `freebox`, `home_assistant`, `tapo`. Redémarrage après 200 s d'arrêt avec une coupure d'entité ouverte : période fermée à `last_seen_at`, coupures de composants et d'entité fermées en `agent_stopped`, nouvelle période et nouvelles coupures ouvertes pour ce qui était encore indisponible. Les champs Freebox `bandwidth_down` / `bandwidth_up` n'ont pas pu être confirmés (faux serveur) : à confirmer sur la box réelle.
- **S14.** Tests réduits : ceux nommés par chaque tâche, plus au plus deux cas limites.

**Goal :** l'agent enregistre les coupures des composants et des entités, ses périodes de présence et les vitesses de la box dans le modèle SQLite v2, puis expose des statistiques sur deux mois par son API.

**Architecture :** évolution de l'agent Python existant (`agent/`, dépôt `reseau-maison`). `schema.py` crée le schéma v2 et migre la v1. `store.py` écrit un cycle de collecte en une transaction. `stats.py` calcule disponibilité et séries à la lecture. `api.py` expose `/stats/*`. La purge garde 65 jours. L'application Android n'est pas dans ce plan : elle aura sa conception et son plan.

**Tech Stack :** Python 3.12, SQLite (module standard), FastAPI, httpx, pytest (déjà en place).

**Spec :** `doc/superpowers/specs/2026-12-10-statistiques-stockage-design.md` et le modèle de données `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md` (schéma SQL, dictionnaire, règles). Les exécutants lisent les deux. La v1 est décrite dans `doc/superpowers/specs/2026-12-10-reseau-maison-design.md` et `doc/superpowers/plan/2026-12-10-reseau-maison.md`.

Le code de la v1 n'a pas pu être relu en rédigeant ce plan. Avant chaque tâche, lire les fichiers à modifier et suivre leurs conventions. Si un nom de ce plan diffère du code réel, garder le nom du code et corriger le plan et la conception (règle de documentation ci-dessous).
- **Libellé Tapo et métriques Freebox.** Le libellé Tapo diffère entre `/status` (« Wifi Tapo », inchangé depuis la v1) et `/stats` (« Appareils Tapo », table `components`) : à trancher dans la conception Android v2. Les métriques Freebox de `/status` peuvent désormais inclure `line_down_mbps` et `line_up_mbps` (le parseur Android doit tolérer les clés supplémentaires).


## Global Constraints

- Heures en UTC, texte `AAAA-MM-JJThh:mm:ssZ`. Les jours des statistiques sont découpés en heure de Paris (`Europe/Paris`) au calcul seulement.
- Schéma : exactement celui de la section « Schéma SQL » du modèle de données. `PRAGMA foreign_keys = ON` à chaque connexion, `PRAGMA user_version = 2`.
- Un cycle de collecte (60 s, inchangé) s'écrit dans une seule transaction.
- Coupure d'un composant : ouverte au premier contrôle raté, fermée au premier contrôle réussi (`recovered`). Le composant `agent` n'a jamais de coupure.
- Entité en coupure : état `unavailable` seulement. `unknown` n'en est pas une.
- Démarrage de l'agent : si la dernière présence date de plus de 3 minutes, la période est fermée à `last_seen_at`, les coupures ouvertes sont fermées à cet instant avec `agent_stopped`, une nouvelle période s'ouvre. Sinon la période continue.
- Home Assistant injoignable : aucune lecture d'entités, aucune coupure d'entité ouverte. Le temps de coupure de `home_assistant` est retiré du temps observé des entités.
- Conservation 65 jours (`keep_days`), purge chaque nuit dans l'ordre : `entity_outages`, `component_outages`, `speed_samples`, `observation_periods`, `entities`.
- Vitesses en Mb/s (1 Mb/s = 1 000 000 bits/s).
- API de statistiques en lecture seule, même jeton Bearer. `days` vaut 60 par défaut et est plafonné à `keep_days`.
- L'alerte de 60 minutes sur Home Assistant (`alert_state` dans `kv`) et `/status` ne changent pas pour l'utilisateur.
- Documentation (règle du projet) : toute modification du comportement, du schéma ou de l'API met à jour, dans la même tâche, la conception, ce plan et le modèle de données.

## Review Focus

1. Agent redémarré après une longue panne avec des coupures ouvertes : elles sont fermées à la dernière présence connue, sans durée inventée (Task 2).
2. Première mise à niveau sur une base v1 vide ou incomplète (composant absent, trous dans les contrôles) : migration sans erreur, rejouable, `checks` intacte (Task 1).
3. Entité qui disparaît puis revient sous le même identifiant, ou vue pour la première fois déjà indisponible (Task 3).
4. Fenêtre qui coupe une coupure en deux, coupure en cours, fenêtre sans aucun temps observé : pas de division par zéro (Task 5).
5. Identifiant d'entité inconnu, `days` invalide ou supérieur à la conservation, base vide : réponse propre, jamais une erreur 500 (Task 8).

---

### Task 1 : Schéma v2, migration et conformité au modèle documenté

**Files :**

- Create : `agent/src/reseau_agent/schema.py`, `agent/src/reseau_agent/timeutil.py` (sauf si la v1 a déjà un format de date équivalent : le réutiliser)
- Test : `agent/tests/test_schema.py`, `agent/tests/test_schema_documented.py`

**Interfaces :**

- Produces :

```python
SCHEMA_V2_SQL: str  # copie exacte de la section « Schéma SQL » du modèle de données ; la table kv existe déjà : CREATE TABLE IF NOT EXISTS

def to_iso(dt: datetime) -> str            # UTC, AAAA-MM-JJThh:mm:ssZ
def from_iso(s: str) -> datetime           # UTC, aware
def connect(path: str) -> sqlite3.Connection   # foreign_keys=ON, row_factory=sqlite3.Row
def ensure_schema(conn: sqlite3.Connection) -> None   # crée la v2 ; si la table checks existe et user_version < 2, appelle migrate_v1_to_v2

@dataclass(frozen=True)
class MigrationReport:
    component_outages: int
    speed_samples: int
    observation_periods: int

def migrate_v1_to_v2(conn: sqlite3.Connection) -> MigrationReport
```

- [ ] **Step 1 : tests en échec dans `test_schema.py`** : `test_ensure_schema_creates_all_tables_and_sets_user_version_2`, `test_foreign_keys_are_enforced` (une coupure sur un composant inconnu lève `IntegrityError`), `test_second_open_outage_for_same_component_is_rejected`, `test_closed_outage_needs_end_reason_and_ordered_dates`, `test_migration_converts_v1_checks`, `test_migration_is_idempotent`, `test_migration_on_empty_v1_database`, `test_migration_with_missing_component_and_gaps`, `test_checks_table_is_left_untouched`. Les fixtures v1 utilisent le `CREATE TABLE checks` lu dans `store.py` de la v1. Exemple :

```python
def test_migration_converts_v1_checks(tmp_path):
    conn = make_v1_db(tmp_path)   # 10 min de contrôles : freebox ok, puis 3 min ko, puis ok ; agent chaque minute
    report = migrate_v1_to_v2(conn)
    assert report.component_outages == 1
    assert conn.execute('SELECT end_reason FROM component_outages').fetchone()[0] == 'recovered'
    assert conn.execute('SELECT COUNT(*) FROM speed_samples').fetchone()[0] == 7
    assert conn.execute('PRAGMA user_version').fetchone()[0] == 2
```

- [ ] **Step 2 : test de conformité dans `test_schema_documented.py`** : `EXPECTED_COLUMNS = {table: [(nom, type, not_null, pk), ...]}` écrit à partir du dictionnaire de données (les 32 colonnes des 8 tables), et `EXPECTED_FKS` (les 3 relations). `test_schema_matches_documented_model` compare avec `PRAGMA table_info` et `PRAGMA foreign_key_list`. Ce test casse si le code et le modèle documenté divergent.
- [ ] **Step 3 : lancer** `pytest agent/tests/test_schema.py agent/tests/test_schema_documented.py -v`, attendu : FAIL.
- [ ] **Step 4 : implémenter** `schema.py`. Migration : par composant (`freebox`, `home_assistant`, `tapo`), parcourir `checks` par heure : passage de ok à ko ouvre une coupure à l'heure du contrôle, retour à ok la ferme (`recovered`). Les lignes `agent` donnent les périodes (trou de plus de 3 minutes = arrêt) ; une coupure ouverte au moment d'un trou est fermée à la dernière ligne avant le trou (`agent_stopped`). Les lignes `freebox` réussies donnent les échantillons de vitesse (`down_mbps`, `up_mbps`, débit de ligne vide). `current_status` reprend le dernier contrôle de chaque composant. Rien n'est supprimé de `checks`.
- [ ] **Step 5 : lancer** les mêmes tests, attendu : PASS.
- [ ] **Step 6 : commit** `git add agent && git commit -m "feat(agent): schema v2 et migration depuis la v1"`

### Task 2 : Écriture d'un cycle pour les composants et la box

**Files :**

- Modify : `agent/src/reseau_agent/store.py`, `agent/src/reseau_agent/models.py`, `agent/tests/conftest.py` (le helper devient `check(component, at, ok=True, metrics=None)`)
- Test : `agent/tests/test_store_components.py`

**Interfaces :**

- Consumes : `connect`, `ensure_schema`, `to_iso` (Task 1).
- Produces :

```python
@dataclass(frozen=True)
class SpeedSample:
    sampled_at: datetime
    rate_down_mbps: float
    rate_up_mbps: float
    line_down_mbps: float | None
    line_up_mbps: float | None

@dataclass(frozen=True)
class EntityState:   # utilisé à partir de la Task 3
    entity_id: str
    friendly_name: str | None
    domain: str
    state: str

RESTART_GAP = timedelta(minutes=3)

class Store:
    def __init__(self, path: str) -> None   # connect + ensure_schema ; expose self.conn
    def start_observation(self, now: datetime) -> None
    def record_cycle(self, now: datetime, results: list[CheckResult],
                     speed: SpeedSample | None = None,
                     entities: list[EntityState] | None = None) -> None
    def latest(self) -> dict[str, CheckResult]   # lu depuis current_status
    # get_kv et set_kv inchangés ; purge_older_than est remplacée en Task 6
```

- [ ] **Step 1 : tests en échec** : `test_record_cycle_upserts_current_status_for_each_component`, `test_first_failed_check_opens_outage_at_that_time`, `test_second_failed_check_does_not_open_second_outage`, `test_first_success_closes_outage_recovered`, `test_agent_component_never_gets_an_outage`, `test_first_start_opens_observation_period`, `test_restart_within_3_minutes_continues_period`, `test_record_cycle_updates_last_seen_each_cycle`, `test_speed_sample_is_stored`, `test_no_speed_sample_when_box_is_down`, `test_cycle_is_atomic` (un résultat dont le composant est inconnu lève `IntegrityError` et `current_status` reste inchangé), et :

```python
def test_restart_after_gap_closes_period_and_open_outages_agent_stopped(tmp_path):
    t0 = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)
    store = Store(str(tmp_path / 't.db'))
    store.start_observation(t0)
    store.record_cycle(t0, [check('home_assistant', t0, ok=False)])
    t1 = t0 + timedelta(minutes=1)
    store.record_cycle(t1, [check('home_assistant', t1, ok=False)])
    store.start_observation(t0 + timedelta(hours=3))
    row = store.conn.execute('SELECT ended_at, end_reason FROM component_outages').fetchone()
    assert (row['ended_at'], row['end_reason']) == (to_iso(t1), 'agent_stopped')
    assert store.conn.execute('SELECT COUNT(*) FROM observation_periods').fetchone()[0] == 2
```

- [ ] **Step 2 : lancer** `pytest agent/tests/test_store_components.py -v`, attendu : FAIL.
- [ ] **Step 3 : implémenter** `Store`. `record_cycle` ouvre une transaction (`with self.conn:`) qui écrit `current_status`, les coupures de composants, la période d'observation en cours, l'échantillon de vitesse et, quand `entities` n'est pas `None`, délègue aux tables d'entités (Task 3).
- [ ] **Step 4 : lancer** les tests de la tâche et `pytest agent -v`, attendu : PASS (les anciens tests de la v1 qui dépendaient de `checks` sont adaptés au nouveau comportement, `latest()` incluse).
- [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): cycle ecrit coupures, periodes et vitesses"`

### Task 3 : Entités : lecture, exclusion et coupures

**Files :**

- Create : `agent/src/reseau_agent/entities.py`
- Modify : `agent/src/reseau_agent/store.py`
- Test : `agent/tests/test_store_entities.py`, `agent/tests/test_entities.py`

**Interfaces :**

- Consumes : `EntityState`, `Store.record_cycle` (Task 2).
- Produces :

```python
def parse_states(raw: list[dict], exclude: list[str]) -> list[EntityState]
    # raw = réponse de /api/states ; exclude = motifs fnmatch sur entity_id ; domain = partie avant le point
```

- [ ] **Step 1 : tests en échec** dans `test_store_entities.py` : `test_entity_becoming_unavailable_opens_outage_and_recovery_closes_it`, `test_unknown_state_is_not_an_outage`, `test_entity_first_seen_unavailable_opens_outage_at_first_seen`, `test_removed_entity_closes_open_outage_entity_removed`, `test_entity_returning_after_removal_is_tracked_again_without_duplicate_row`, `test_entities_none_leaves_entity_tables_untouched`, `test_friendly_name_is_updated`, `test_last_seen_at_is_updated_every_cycle`. Dans `test_entities.py` : `test_parse_states_applies_exclusion_patterns` (`device_tracker.*` exclu), `test_parse_states_extracts_domain`.
- [ ] **Step 2 : lancer** les deux fichiers, attendu : FAIL.
- [ ] **Step 3 : implémenter** `parse_states` et la partie entités de `record_cycle` : insertion ou mise à jour de `entities` (`first_seen_at` conservé, `last_seen_at` mis à jour pour toute la liste), ouverture et fermeture des `entity_outages`. Une entité absente de la liste ferme sa coupure ouverte avec `entity_removed`.
- [ ] **Step 4 : lancer** les tests, attendu : PASS.
- [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): suivi des entites et de leurs coupures"`

### Task 4 : Freebox : débit de la ligne et échantillon de vitesse

**Files :**

- Modify : `agent/src/reseau_agent/collectors/freebox.py`
- Test : `agent/tests/test_freebox_line.py`

**Interfaces :**

- Consumes : `CheckResult`, `SpeedSample` (Task 2).
- Produces :

```python
def speed_from_result(result: CheckResult) -> SpeedSample | None   # None si result.ok est faux
```

`FreeboxCollector.check` ajoute `line_down_mbps` et `line_up_mbps` à ses mesures (déjà `down_mbps`, `up_mbps`).

- [ ] **Step 1 : tests en échec** : `test_check_includes_line_speeds_converted_to_mbps` (`bandwidth_down` de 940 000 000 bits/s donne 940.0), `test_check_without_line_fields_omits_them`, `test_speed_from_result_maps_rate_and_line`, `test_speed_from_result_is_none_when_box_is_down`.
- [ ] **Step 2 : lancer** `pytest agent/tests/test_freebox_line.py -v`, attendu : FAIL.
- [ ] **Step 3 : implémenter** en lisant `bandwidth_down` et `bandwidth_up` (bits/s) dans la réponse de `connection/`. Les noms exacts sont à confirmer sur la réponse réelle de la box (documentation Freebox OS).
- [ ] **Step 4 : lancer** les tests, attendu : PASS.
- [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): debit de ligne freebox et echantillons de vitesse"`

### Task 5 : Calcul des statistiques

**Files :**

- Create : `agent/src/reseau_agent/stats.py`
- Test : `agent/tests/test_stats.py` (avec un helper `seeded_store` dans `conftest.py` qui écrit périodes, coupures et échantillons)

**Interfaces :**

- Consumes : `Store.conn`, `from_iso`, `to_iso`.
- Produces :

```python
Interval = tuple[datetime, datetime]
def intersect(a: list[Interval], b: list[Interval]) -> list[Interval]
def subtract(a: list[Interval], b: list[Interval]) -> list[Interval]

@dataclass(frozen=True)
class Window:
    start: datetime
    end: datetime

@dataclass(frozen=True)
class DayStat:
    date: str                      # AAAA-MM-JJ, heure de Paris
    availability_pct: float | None

@dataclass(frozen=True)
class OutageStats:
    availability_pct: float | None   # None si aucun temps observé
    observed_pct: float              # part de la fenêtre où l'agent tournait
    outage_count: int
    total_downtime_s: int
    longest_outage_s: int
    daily: list[DayStat]

def component_stats(store: Store, component: str, window: Window, now: datetime, tz: str = 'Europe/Paris') -> OutageStats
def entity_stats(store: Store, entity_id: str, window: Window, now: datetime, tz: str = 'Europe/Paris') -> OutageStats

class StatsService:   # produit les dictionnaires JSON de l'API (Task 8)
    def __init__(self, store: Store, tz: str, keep_days: int, now: Callable[[], datetime]) -> None
    def components(self, days: int) -> dict
    def box(self, days: int) -> dict
    def entities(self, days: int, limit: int, offset: int) -> dict
    def entity(self, entity_id: str, days: int) -> dict | None   # None si l'entité est inconnue
```

- [ ] **Step 1 : tests en échec** : `test_intersect_and_subtract`, `test_availability_is_100_without_outage`, `test_outage_straddling_window_start_is_truncated`, `test_open_outage_counts_until_now`, `test_unobserved_gap_is_neither_up_nor_down` (PC éteint 1 jour : `observed_pct` baisse, la disponibilité se calcule sur le temps observé), `test_window_without_observed_time_gives_none_not_an_error`, `test_entity_stats_remove_home_assistant_outage_from_observed_time`, `test_box_speed_daily_avg_min_max`, et :

```python
def test_daily_series_uses_paris_days(tmp_path):
    store, now = seeded_store(tmp_path, observed=('2026-12-09T00:00:00Z', '2026-12-11T00:00:00Z'),
                              outages=[('freebox', '2026-12-09T23:30:00Z', '2026-12-10T00:10:00Z')])
    w = Window(from_iso('2026-12-09T00:00:00Z'), from_iso('2026-12-11T00:00:00Z'))
    day = {d.date: d.availability_pct for d in component_stats(store, 'freebox', w, now).daily}
    assert day['2026-12-09'] == 100.0      # 23:30 UTC = 00:30 le 10 à Paris
    assert day['2026-12-10'] < 100.0
```

- [ ] **Step 2 : lancer** `pytest agent/tests/test_stats.py -v`, attendu : FAIL.
- [ ] **Step 3 : implémenter.** Formule : disponibilité = 1 − (coupures ∩ fenêtre ∩ temps observé) / (temps observé ∩ fenêtre). Temps observé d'une entité = périodes d'observation moins les coupures du composant `home_assistant`. `StatsService` assemble les formes JSON décrites en Task 8.
- [ ] **Step 4 : lancer** les tests, attendu : PASS.
- [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): calcul des statistiques de disponibilite"`

### Task 6 : Purge à 65 jours

**Files :**

- Modify : `agent/src/reseau_agent/store.py` (remplace `purge_older_than`), `agent/src/reseau_agent/main.py` (`purge_loop`)
- Test : `agent/tests/test_purge.py`

**Interfaces :**

- Produces :

```python
@dataclass(frozen=True)
class PurgeReport:
    entity_outages: int
    component_outages: int
    speed_samples: int
    observation_periods: int
    entities: int

def Store.purge(self, limit: datetime) -> PurgeReport   # dans l'ordre fixé par les contraintes globales
```

- [ ] **Step 1 : tests en échec** : `test_purge_deletes_old_closed_outages_samples_and_periods`, `test_open_outages_are_never_purged`, `test_outage_straddling_the_limit_is_kept_whole`, `test_entity_with_remaining_outage_is_kept`, `test_unseen_entity_without_outage_is_deleted`, `test_components_current_status_and_kv_are_untouched`, `test_purge_on_empty_database_returns_zeros`, `test_purge_order_never_violates_foreign_keys`.
- [ ] **Step 2 : lancer** `pytest agent/tests/test_purge.py -v`, attendu : FAIL.
- [ ] **Step 3 : implémenter** `Store.purge` dans une transaction, et brancher `purge_loop(store, keep_days)` dessus (03:00 heure locale, `keep_days` = 65 par défaut).
- [ ] **Step 4 : lancer** les tests, attendu : PASS.
- [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): purge a 65 jours dans l'ordre des contraintes"`

### Task 7 : Cycle de collecte, configuration et démarrage

**Files :**

- Modify : `agent/src/reseau_agent/main.py`, `agent/src/reseau_agent/config.py`, `agent/config.example.toml`, `agent/README.md`
- Test : `agent/tests/test_cycle.py`

**Interfaces :**

- Consumes : `Store`, `parse_states`, `speed_from_result`, `tapo_check`, `AlertTracker`, `NtfyNotifier`.
- Produces : trois champs de `Config` : `entity_exclude: list[str] = []`, `keep_days: int = 65`, `timezone: str = 'Europe/Paris'`. `run_cycle` lit les états Home Assistant une fois, en tire les entités et le contrôle Tapo, puis appelle `store.record_cycle(now, results, speed, entities)` (`entities=None` si Home Assistant ne répond pas). Le démarrage appelle `store.start_observation(now)` avant la boucle.

* [ ] **Step 1 : tests en échec** : `test_cycle_passes_entities_and_speed_to_the_store`, `test_cycle_with_home_assistant_down_passes_no_entities_and_records_the_outage`, `test_down_alert_still_sent_once_after_60_minutes`, `test_startup_calls_start_observation_once`, `test_status_endpoint_still_reads_latest_state`.
* [ ] **Step 2 : lancer** `pytest agent/tests/test_cycle.py -v`, attendu : FAIL.
* [ ] **Step 3 : implémenter** les changements de `run_cycle`, du démarrage et de la config, et décrire dans le README les nouvelles clés (`entity_exclude`, `keep_days`, `timezone`) et la migration au premier démarrage.
* [ ] **Step 4 : lancer** `pytest agent -v`, attendu : tout PASS.
* [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): cycle v2, configuration et demarrage"`

### Task 8 : API de statistiques

**Files :**

- Modify : `agent/src/reseau_agent/api.py`
- Test : `agent/tests/test_api_stats.py` (vraie `StatsService` sur une base temporaire alimentée par `record_cycle`)

**Interfaces :**

- Consumes : `StatsService` (Task 5).
- Produces : `create_app(token, get_latest, get_states, stats: StatsService | None = None, keep_days: int = 65) -> FastAPI` (sans `stats`, les routes `/stats` répondent 503 `{"error": "stats_unavailable"}` ; entité inconnue : 404 `{"error": "entity_not_found"}`), avec quatre routes en lecture seule, jeton Bearer, paramètre `days` :
  - `GET /stats/components` : `{generated_at, days, observed_pct, components: [{id, label, availability_pct, outage_count, total_downtime_s, longest_outage_s, daily: [{date, availability_pct}]}]}`.
  - `GET /stats/box` : `{generated_at, days, availability: {...comme un composant}, speeds: {summary: {...}, daily: [{date, rate_down_mbps: {avg, min, max}, rate_up_mbps, line_down_mbps, line_up_mbps}]}}`.
  - `GET /stats/entities?limit&offset` : `{generated_at, days, total, entities: [{entity_id, friendly_name, domain, availability_pct, outage_count, longest_outage_s, currently_down}]}`, de la moins à la plus disponible. Le paramètre limit vaut 500 par défaut et 1000 au plus : l'application charge toutes les entités en une requête, puis les fusionne avec /entities par entity\_id.
  - `GET /stats/entities/{entity_id}` : `{entity_id, friendly_name, availability_pct, observed_pct, outages: [{started_at, ended_at, end_reason}], daily: [...]}`.

* [ ] **Step 1 : tests en échec** : `test_stats_routes_require_the_token` (401 sans jeton ou avec un faux), `test_days_defaults_to_60`, `test_days_above_keep_days_is_clamped` (la réponse porte `days == 65`), `test_invalid_days_returns_422` (zéro, négatif, texte), `test_unknown_entity_returns_404_with_error_body` (`{'error': 'entity_not_found'}`), `test_empty_database_returns_200_with_null_availability_and_empty_lists`, `test_entities_are_sorted_from_least_to_most_available`, `test_components_shape_lists_labels`.
* [ ] **Step 2 : lancer** `pytest agent/tests/test_api_stats.py -v`, attendu : FAIL.
* [ ] **Step 3 : implémenter** les routes (la dépendance de jeton existante est réutilisée) et brancher `StatsService` dans le démarrage de l'agent.
* [ ] **Step 4 : lancer** `pytest agent -v`, attendu : tout PASS.
* [ ] **Step 5 : commit** `git add agent && git commit -m "feat(agent): api /stats"`

### Task 9 : Vérification de bout en bout et documentation

**Files :**

- Modify : `doc/superpowers/specs/2026-12-10-statistiques-stockage-design.md`, `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md`, `doc/superpowers/plan/2026-12-10-statistiques-stockage.md`, `agent/README.md`

* [ ] **Step 1 : lancer** `pytest agent -v`, attendu : tout PASS, dont `test_schema_matches_documented_model`.
* [x] **Step 2 (amendé S10, fait) : essai sur une copie de la base v1** : copier la base, démarrer l'agent dessus, attendre 3 cycles, puis `sqlite3 <base> "PRAGMA user_version; SELECT COUNT(*) FROM current_status; SELECT COUNT(*) FROM observation_periods;"`, attendu : `2`, `4`, au moins `1`. Appeler `curl -H "Authorization: Bearer <jeton>" http://<ip-pc>:<port>/stats/components`, attendu : 3 composants avec leur disponibilité.
* [ ] **Step 3 : essai de redémarrage** : arrêter le service 5 minutes pendant qu'une coupure d'entité est ouverte, le relancer, attendu : une période fermée, la coupure fermée avec `agent_stopped`, une nouvelle période ouverte.
* [ ] **Step 4 : mettre la documentation à jour** : copier les trois documents (conception, modèle de données, ce plan) à jour dans `doc/superpowers/`, y reporter tout écart rencontré pendant la réalisation (noms réels des colonnes de `checks`, noms des champs de la Freebox, formes JSON de l'API), et mettre à jour `agent/README.md`.
* [ ] **Step 5 : commit** `git add doc agent && git commit -m "docs: conception, modele de donnees et plan a jour"`
