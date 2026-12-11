# Application Android V3.2 : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** réaliser les 14 suggestions de la revue UI/UX du 11 décembre 2026 (`doc/revues/2026-12-11-revue-ui.md`).

**Architecture :** surtout dans l'application. Une seule tâche touche l'agent (V3.2-5, collecteur Tapo et `/status`), en lecture seule et sans changement de schéma SQLite. La logique pure va dans des fonctions testées d'abord (`EntityModel.kt`, `ui/HomeBanner.kt`, `ui/Format.kt`, nouveaux fichiers cités) ; les écrans Compose se vérifient sur le téléphone à la fin.

**Technique :** Kotlin, Jetpack Compose, Material 3 (`ModalBottomSheet`, `LinearProgressIndicator` déjà fournis), JUnit 4 ; agent Python 3.12, pytest.

**Spec :** `doc/superpowers/specs/app-v3-design.md` (à compléter d'une section « Changements de la V3.2 ») ; données : `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md` ; revue : `doc/revues/2026-12-11-revue-ui.md` (numéros de suggestion entre parenthèses ci-dessous).

## Contraintes globales

- Ni merge ni push sans demander. Branche `feat/app-v3.2` (dossier principal, depuis `main`). Une tâche = un commit, terminé par `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Ne commite que les fichiers de la tâche : le dossier principal contient des changements de l'utilisateur non commités (`agent/README.md`, `CLAUDE.md`, `pack-v3.zip`, specs non suivies) qu'il ne faut ni commiter ni modifier.
- Jamais `config.toml`, jeton, adresse privée de l'agent ni topic ntfy, nulle part. Jamais `ui-captures/` ni `ui_preview.png`.
- Aucune nouvelle dépendance (ni navigation, ni graphiques, ni `material-icons-extended`, ni Glance). Icônes dessinées à la main dans `ui/Icons.kt`.
- Application en lecture seule : seuls des `GET` vers l'agent.
- Couleurs uniquement depuis `LocalAppColors` ; tout nouveau texte dans `res/values/strings.xml`.
- Logique pure : test d'abord. Chaque commit met à jour la spec (et le modèle de données pour V3.2-5) et coche ce plan.
- Version finale : `versionName` « 3.2 », `versionCode` 5.
- App : depuis `android\`, `.\gradlew.bat testDebugUnitTest assembleDebug`. Agent : depuis `agent\`, `.venv\Scripts\python -m pytest -v`.
- Pas d'adb pendant le développement : la vérification sur le téléphone se fait à la fin (V3.2-16).

## Points d'attention pour la revue

1. Agent plus ancien que l'application (sans `offline_ids`, sans `line_down_mbps`) : la 3.2 doit s'afficher comme la 3.1, sans « null » ni plantage. Tests dans V3.2-3 et V3.2-6.
2. `observed_pct` absent ou égal à 100 : aucune note « mesuré sur… ». Test dans V3.2-4.
3. Un état Home Assistant inconnu de la table de traduction reste affiché tel quel ; un horodatage invalide n'est pas interprété comme une date. Test dans V3.2-7.
4. Plusieurs composants en panne à la fois : la bannière les nomme tous, sans couper la ligne au milieu d'un nom. Test dans V3.2-6.
5. Offre Freebox non choisie dans Réglages : aucune comparaison affichée, aucune valeur par défaut inventée. Test dans V3.2-14.

## Durées estimées

Estimations pour l'agent développeur, builds compris. Repère : la V3.1 (4 tâches estimées 25 à 40 min) a pris 8 min réelles ; les chiffres ci-dessous restent prudents.

| Tâche | Suggestion | Durée estimée |
| --- | --- | --- |
| V3.2-1 Schéma de couleurs Material | 6 | 5 à 10 min |
| V3.2-2 Accessibilité TalkBack | 5 | 10 à 15 min |
| V3.2-3 Trafic et débit de la ligne | 1 | 15 à 20 min |
| V3.2-4 Couverture de mesure, jours sans mesure | 2 | 10 à 15 min |
| V3.2-5 Agent : Tapo `unknown` et `offline_ids` | 3 (d, données de c) | 10 à 15 min |
| V3.2-6 Bannière explicite et panneau Tapo | 3 (a, b, c) | 15 à 25 min |
| V3.2-7 États Home Assistant traduits | 4 | 10 à 15 min |
| V3.2-8 Recherche : Effacer, vidée au retour | 7 | 5 à 10 min |
| V3.2-9 Icônes par domaine | 8 | 10 à 20 min |
| V3.2-10 Chargement et hors ligne | 9 | 10 à 15 min |
| V3.2-11 Pastille VPN | 10 | 5 à 10 min |
| V3.2-12 Carte « À surveiller » | 11 | 15 à 20 min |
| V3.2-13 Temps d'arrêt et panneau d'un jour | 12 | 15 à 25 min |
| V3.2-14 Offre Freebox | 13 | 15 à 20 min |
| V3.2-15 Corrections de cohérence | 14 | 15 à 25 min |
| V3.2-16 Version 3.2 et vérification (téléphone, hors agent) | — | 30 à 45 min |
| **Total agent (V3.2-1 à 15)** | | **environ 2 h 45 à 4 h 15** (au rythme de la V3.1 : plutôt 45 min à 1 h 30) |

## Tâches

### V3.2-1 : schéma de couleurs Material complet (6)
**Durée estimée :** 5 à 10 min
**Fichiers :** `ui/Theme.kt`, spec.
- [x] Ajouter le jeton `onPrimary` à `AppColors` (#FFFFFF clair, #062E6F sombre) et au tableau des jetons de la spec.
- [x] Dans `AppTheme`, passer à `lightColorScheme` / `darkColorScheme` : `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, `background`, `onBackground` (= `onSurface`), `surface`, `onSurface`, `surfaceVariant` (= `neutralChip`), `onSurfaceVariant`, `surfaceContainer`, `surfaceContainerLow`, `surfaceContainerHigh`, `surfaceContainerHighest` (= `navBar` pour les quatre), `outline`, `outlineVariant` (= `outlineCard`), `error`, `errorContainer`, `onErrorContainer`. Aucune autre couleur écrite en dur.
- [x] Build ; commit `feat(app): V3.2-1 schéma de couleurs Material complet`.

### V3.2-2 : accessibilité TalkBack (5)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/Components.kt`, `ui/MainNav.kt`, `ui/HomeScreen.kt`, `ui/EntitiesScreen.kt`, nouveau `ui/DayStripA11y.kt`, test `ui/DayStripA11yTest.kt`, `strings.xml`, spec.
**Interfaces :** produit `fun dayStripDescription(days: Int, down: Set<Int>, unknown: Set<Int>): String`.
- [x] Test d'abord `DayStripA11yTest` : `dayStripDescription(60, setOf(3, 4), setOf(0)) == "60 jours : 57 disponibles, 2 avec coupure, 1 sans mesure"` ; `dayStripDescription(7, emptySet(), emptySet()) == "7 jours : 7 disponibles"` ; un jour à la fois dans `down` et `unknown` compte en coupure.
- [x] Implémenter, puis : `DayStrip` reçoit `Modifier.semantics { contentDescription = … }` ; `SegmentedSelector` utilise `selectable(selected, role = Role.RadioButton)` ; `FilterChip` utilise `selectable(selected, role = Role.Checkbox)` ; `NavItem` utilise `selectable(active, role = Role.Tab)` ; titre de bannière d'Accueil en `liveRegion = LiveRegionMode.Polite` ; en-têtes de groupe d'Entités en `heading()`.
- [x] Tests et build ; commit `feat(app): V3.2-2 accessibilité TalkBack`.

### V3.2-3 : trafic et débit de la ligne (1)
**Durée estimée :** 15 à 20 min
**Fichiers :** `StatsViewModel.kt` (`HomeKpis`), `ui/HomeScreen.kt` (`ComponentRow`), `ui/StatsScreen.kt` (`SpeedCard`), `ui/Format.kt`, `FormatTest.kt`, `StatsViewModelTest.kt`, `strings.xml`, spec.
**Interfaces :** produit `fun formatLineRate(mbps: Double?): String?` (null si absent ; « 1 Gb/s » à partir de 1000, sinon « 940 Mb/s ») ; `HomeKpis` garde `avgDownMbps7` (trafic) et ajoute `lineDownMbps7: Double?` (= `summary.lineDown.max`).
Choix fixés : le Maximum devient « Pic instantané » (on garde l'échelle sur les moyennes) ; la carte Accueil s'appelle « Trafic moyen » (« descendant, 7 jours ») ; la ligne Freebox affiche « Ligne 1 Gb/s · trafic 42 Mb/s ↓ » si `line_down_mbps` est dans `/status`, sinon « Trafic 42 Mb/s ↓ · 8 Mb/s ↑ ».
- [x] Tests d'abord : `formatLineRate(1000.0) == "1 Gb/s"`, `formatLineRate(8000.0) == "8 Gb/s"`, `formatLineRate(940.0) == "940 Mb/s"`, `formatLineRate(null) == null` ; dans `StatsViewModelTest`, un `/stats/box` sans `line_down_mbps` donne `lineDownMbps7 == null` et `avgDownMbps7` inchangé.
- [x] Implémenter. Carte « Trafic descendant » dans Statistiques ; sous les trois chiffres, ligne « Débit de la ligne : min à max » depuis `summary.lineDown` (« 1 Gb/s (stable) » si min = max), absente si nulle.
- [x] Tests et build ; commit `feat(app): V3.2-3 trafic et débit de la ligne`.

### V3.2-4 : couverture de mesure et jours sans mesure (2)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/Format.kt`, `FormatTest.kt`, `ui/Components.kt` (`DayStrip`), `ui/StatsScreen.kt`, `ui/EntityDetailScreen.kt`, `strings.xml`, spec.
**Interfaces :** produit `fun coverageNote(observedPct: Double?, days: Int): String?`.
- [x] Tests d'abord : `coverageNote(3.3, 60) == "mesuré sur 2 j sur 60"` (jours arrondis, au moins 1) ; `coverageNote(96.0, 60) == null` ; `coverageNote(null, 60) == null` ; `coverageNote(100.0, 7) == null`.
- [x] Implémenter ; afficher la note sous la pastille « % disponible » (Statistiques) et sous le pourcentage du Détail. Dans `DayStrip`, un jour sans mesure devient une barre basse de 4 dp en couleur `outline` ; légende sous la bande d'Entités/Détail : « ▮ disponible · ▄ coupure · ▁ sans mesure ».
- [x] Tests et build ; commit `feat(app): V3.2-4 couverture de mesure`.

### V3.2-5 : agent, Tapo `unknown` et liste des appareils hors ligne (3 d, données de 3 c)
**Durée estimée :** 10 à 15 min
**Fichiers :** `agent/src/reseau_agent/collectors/tapo.py`, `agent/src/reseau_agent/api.py`, `agent/tests/test_collectors.py`, `agent/tests/test_api.py`, modèle de données, spec.
**Interfaces :** `tapo_check` met dans `metrics` la clé `offline_ids` (liste triée des `entity_id` hors ligne) ; `/status` sort cette clé de `metrics` et la renvoie à part dans le composant : `"offline": [...]` (toujours présent pour `tapo`, absent pour les autres). `metrics` reste un objet de nombres. Pas de changement de schéma : `metrics_json` est déjà un objet JSON libre.
- [x] Tests d'abord : `_OFFLINE_STATES == {"unavailable"}` (un appareil `unknown` compte en ligne, comme la règle E4) ; un appareil absent des états compte hors ligne et figure dans `offline_ids` ; `/status` renvoie `offline` pour `tapo` et un `metrics` sans `offline_ids`.
- [x] Implémenter ; mettre à jour le tableau `metrics_json` du modèle de données (« Tapo : `online`, `total`, `offline_ids` ») et la règle `unknown`.
- [x] `pytest -v` vert ; commit `feat(agent): V3.2-5 Tapo, unknown en ligne et appareils hors ligne`. Rappeler dans le rapport que l'agent doit être réinstallé par l'utilisateur (`pip install -e .` puis redémarrage, voir `agent/README.md`).

### V3.2-6 : bannière explicite et panneau Tapo (3 a, b, c)
**Durée estimée :** 15 à 25 min
**Fichiers :** `ApiClient.kt` (`ComponentStatus`), `ui/HomeBanner.kt`, `HomeBannerTest.kt`, `ui/HomeScreen.kt`, nouveau `ui/TapoSheet.kt`, `strings.xml`, spec.
**Interfaces :** `ComponentStatus` ajoute `val offline: List<String> = emptyList()` (vérifier que le `Json` du client a `ignoreUnknownKeys = true`) ; produit `fun tapoChipText(online: Int, total: Int): String` et étend `homeBanner(...)` sans changer sa signature.
- [x] Tests d'abord dans `HomeBannerTest` : un seul composant en panne → titre « Appareils Tapo : 1 hors ligne » (Tapo) ou « Freebox indisponible » (autre) ; deux en panne → titre « 2 composants indisponibles », détail « Freebox, Appareils Tapo · mis à jour à HH:MM » ; `tapoChipText(3, 4) == "1 hors ligne"`, `tapoChipText(0, 4) == "Hors ligne"`, `tapoChipText(4, 4) == "En ligne"`. Un `/status` sans `offline` se lit sans erreur.
- [x] Implémenter. La ligne Tapo devient cliquable et ouvre un `ModalBottomSheet` « Appareils Tapo » : les appareils de `offline` (nom tiré de `/entities` si déjà chargé, sinon l'identifiant) avec « Indisponible », puis « N autres en ligne ». Sans `offline` (agent ancien), le panneau dit « Détail non fourni par l'agent ».
- [x] Tests et build ; commit `feat(app): V3.2-6 bannière explicite et panneau Tapo`.

### V3.2-7 : états Home Assistant traduits (4)
**Durée estimée :** 10 à 15 min
**Fichiers :** `EntityModel.kt` (`entityStateText`), `EntityModelTest.kt`, spec.
**Interfaces :** `entityStateText(e: Entity, zone: ZoneId = ZoneId.of("Europe/Paris"), today: LocalDate = LocalDate.now(zone)): String` (paramètres par défaut, appels existants inchangés).
- [x] Tests d'abord : `button`/`input_button` à état ISO → « Appuyé hier 19:09 » (via la logique de `formatSince`) ; `event` → « Dernier : 10/12 19:09 » ; `button` à état `unknown` → « Inconnu » (règle V3.1 prioritaire) ; `binary_sensor` non ouvrant `on`/`off` → « Détecté » / « Rien » ; table : `home` « À la maison », `not_home` « Absent », `idle` « Inactif », `playing` « Lecture », `paused` « En pause », `above_horizon` « Levé », `below_horizon` « Couché », `locked` « Verrouillée », `unlocked` « Déverrouillée » ; un état inconnu de la table reste tel quel ; « 2026-13-45 » reste tel quel.
- [x] Implémenter (la bannière du Détail en profite) ; tests et build ; commit `feat(app): V3.2-7 états Home Assistant traduits`.

### V3.2-8 : recherche, bouton Effacer et vidée au retour (7)
**Durée estimée :** 5 à 10 min
**Fichiers :** `ui/EntitiesScreen.kt` (`SearchField`), `EntityListViewModel.kt`, `EntityListViewModelTest.kt`, `ui/Icons.kt` (croix), `strings.xml`, spec.
Choix fixé : la recherche est vidée quand on ouvre l'onglet depuis un autre onglet (même règle que la position, V3.1), et gardée au retour du Détail.
- [x] Test d'abord : `loadForOpening(n + 1)` remet `query` à "" ; un deuxième appel avec le même `n` ne la vide pas.
- [x] Implémenter ; icône « Effacer la recherche » (cible 48 dp) visible si le champ n'est pas vide, qui vide la recherche et remonte la liste. Tests et build ; commit `feat(app): V3.2-8 recherche effaçable`.

### V3.2-9 : icônes d'entités par domaine (8)
**Durée estimée :** 10 à 20 min
**Fichiers :** `ui/Icons.kt`, nouveau `ui/EntityIcons.kt`, test `ui/EntityIconsTest.kt`, `ui/EntitiesScreen.kt`, spec (liste des icônes).
**Interfaces :** produit `enum class EntityIconKind { Bulb, Plug, Drop, Door, Thermo, Computer, Wifi, Home, Gear, Check, Button, Camera, Person, Bolt, Bell, Dot }` et `fun entityIconKind(domain: String, deviceClass: String?): EntityIconKind` ; `EntitiesScreen` associe chaque valeur à un `ImageVector`.
- [x] Tests d'abord : `light` → Bulb ; `switch` → Plug ; classe `humidity` → Drop ; ouvrants → Door ; `sensor` + `temperature` → Thermo ; `sensor` + `power`/`energy` → Bolt ; `update` → Computer ; `device_tracker` → Wifi ; `zone` → Home ; `person` → Person ; `automation`/`script`/`scene` → Gear ; `input_boolean` → Check ; `button`/`input_button` → Button ; `camera` → Camera ; `event` → Bell ; tout le reste (dont `sensor` sans classe) → Dot.
- [x] Dessiner à la main `Button`, `Camera`, `Person`, `Bolt`, `Bell`, `Dot` (grille 24, trait 1,8 comme les autres) ; implémenter ; tests et build ; commit `feat(app): V3.2-9 icônes par domaine`.

### V3.2-10 : états de chargement et hors ligne (9)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/HomeBanner.kt`, `HomeBannerTest.kt`, `ui/StatsScreen.kt`, `strings.xml`, spec.
**Interfaces :** `homeBanner` reçoit en plus `lastResponseAt: Instant? = null` (dernière réponse de `/status`).
- [x] Tests d'abord : bannière « Données périmées » → détail « Dernier contrôle à 13:51 (il y a 12 min) » ; « Impossible de joindre l'agent » avec `lastResponseAt` → détail suivi de « · dernière réponse à 13:58 » ; sans `lastResponseAt`, détail actuel inchangé.
- [x] Implémenter. Statistiques : `LinearProgressIndicator` sous le sélecteur tant que `data.period != selectedPeriod` ; `Unreachable(lastKnown)` avec données → cartes à 60 % d'opacité et bandeau « Données de HH:MM · Réessayer ». Tests et build ; commit `feat(app): V3.2-10 chargement et hors ligne`.

### V3.2-11 : pastille VPN sans fausse alerte (10)
**Durée estimée :** 5 à 10 min
**Fichiers :** `ui/HomeScreen.kt` (`VpnPill`), nouveau `ui/VpnPillModel.kt`, test, `strings.xml`, spec.
**Interfaces :** produit `fun vpnPill(vpn: Boolean, agentReachable: Boolean): Pair<StatusLevel, String>`.
- [x] Tests d'abord : (true, *) → Ok « VPN actif » ; (false, true) → Unknown « Réseau local » ; (false, false) → Error « VPN inactif ».
- [x] Implémenter ; tests et build ; commit `feat(app): V3.2-11 pastille VPN`.

### V3.2-12 : carte « À surveiller » (11)
**Durée estimée :** 15 à 20 min
**Fichiers :** `StatsViewModel.kt`, `StatsViewModelTest.kt`, `ui/StatsScreen.kt`, `ui/MainNav.kt` (ouvrir le Détail ou Entités filtrées), `strings.xml`, spec.
**Interfaces :** `StatsUiState.Data` ajoute `watch: List<EntityStats> = emptyList()` ; produit `fun watchList(stats: List<EntityStats>, n: Int = 5): List<EntityStats>`.
- [x] Tests d'abord : garde les entités avec `outageCount >= 1`, triées par `availabilityPct` croissant puis `entityId`, 5 au plus ; ignore `availabilityPct == null` ; liste vide si aucune coupure. Un échec de `/stats/entities` n'empêche pas les autres cartes (liste vide).
- [x] Test d'abord dans `MainNavTest` : `back` prend un paramètre `detailFrom: Screen` (mémorisé comme `settingsFrom`) ; `back(Screen.Detail, settingsFrom = Screen.Home, detailFrom = Screen.Stats) == Screen.Stats`, et `detailFrom = Screen.Entities` redonne `Screen.Entities` (comportement actuel). Adapter les appels existants.
- [x] Implémenter : carte « À surveiller (N jours) » en bas de Statistiques, lignes « 6 coupures · la plus longue : 2 h » et pourcentage coloré par `Thresholds` ; toucher une ligne ouvre le Détail (retour vers Statistiques) ; « Voir tout » ouvre Entités sur le filtre « Indisponibles ». Carte absente si la liste est vide. Tests et build ; commit `feat(app): V3.2-12 carte À surveiller`.

### V3.2-13 : temps d'arrêt et panneau d'un jour (12)
**Durée estimée :** 15 à 25 min
**Fichiers :** `ui/Format.kt`, `FormatTest.kt`, `ui/StatsScreen.kt`, nouveau `ui/DaySheet.kt`, `ui/EntityDetailScreen.kt`, `strings.xml`, spec.
**Interfaces :** produit `fun downtimeNote(totalDowntimeS: Long, days: Int): String`.
- [x] Tests d'abord : `downtimeNote(5160, 30) == "≈ 1 h 26 d'arrêt sur 30 jours"` ; `downtimeNote(0, 7) == "Aucun arrêt sur 7 jours"` ; `downtimeNote(40, 60) == "≈ 1 min d'arrêt sur 60 jours"` (arrondi à la minute supérieure).
- [x] Implémenter : note sous chaque pourcentage de la carte « Disponibilité, jour par jour ». Toucher une bande ouvre un `ModalBottomSheet` listant les jours sous 100 % (« 5 déc. · 98,6 % »), le plus récent d'abord, ou « Aucun jour avec coupure ». Même panneau sur la bande du Détail, avec les coupures du jour depuis `outages`. Tests et build ; commit `feat(app): V3.2-13 temps d'arrêt et détail d'un jour`.

### V3.2-14 : comparaison avec l'offre Freebox (13)
**Durée estimée :** 15 à 20 min
**Fichiers :** nouveau `FreeboxOffers.kt`, test `FreeboxOffersTest.kt`, `ThemePrefs.kt` (ou un `OfferPrefs` voisin, même SharedPreferences, clé `freebox_offer`), `ui/SettingsScreen.kt`, `ui/StatsScreen.kt`, `strings.xml`, spec (table datée).
**Interfaces :** `enum class FreeboxOffer(val label: String, val maxDownMbps: Int)` avec `None` par défaut ; `fun offerComparison(lineDownMbps: Double?, offer: FreeboxOffer): String?`.
- [x] Avant de coder : vérifier sur free.fr les débits maximaux descendants des offres en vente (la revue cite 8 Gb/s Ultra, 5 Gb/s Pop, 1 Gb/s Révolution Light, d'après lafibreoptique.fr) et recopier la table, datée et sourcée, dans la spec. Ne mettre dans l'enum que des valeurs vérifiées.
- [x] Tests d'abord : `offerComparison(1000.0, <offre 5 Gb/s>) == "Ligne : 1 Gb/s sur 5 Gb/s annoncés"` ; `offerComparison(1000.0, FreeboxOffer.None) == null` ; `offerComparison(null, <offre>) == null` ; une valeur inconnue relue des préférences donne `None`.
- [x] Implémenter : Réglages, carte « Ma box » avec un sélecteur d'offre (« Non précisée » par défaut) ; Statistiques, sous la ligne « Débit de la ligne » (V3.2-3), la comparaison et la note « débit partagé, limité par le port ou le wifi ». Tests et build ; commit `feat(app): V3.2-14 comparaison avec l'offre Freebox`.

### V3.2-15 : corrections de cohérence (14)
**Durée estimée :** 15 à 25 min
**Fichiers :** `ui/Thresholds.kt` (rendre `pctColor` partagé), `ui/EntitiesScreen.kt`, `ui/EntityDetailScreen.kt`, `ui/HomeScreen.kt`, `ui/MainNav.kt`, `ui/SettingsScreen.kt`, nouveau `ConnectionTest.kt`, test `ConnectionTestTest.kt`, `strings.xml`, spec.
**Interfaces :** produit `suspend fun testConnection(api: AgentApi): ConnectionTestResult` avec `sealed interface ConnectionTestResult { Ok; Unauthorized; Unreachable; BadResponse }` (un seul `GET /status`).
- [x] Tests d'abord (`ConnectionTestTest`, avec un faux `AgentApi`) : 200 → Ok « Agent joint, jeton accepté » ; 401 → Unauthorized « Jeton refusé » ; erreur réseau → Unreachable « Agent injoignable à cette adresse » ; JSON invalide → BadResponse.
- [x] Implémenter : pourcentage des lignes d'Entités coloré par les seuils ; carte « Dernières coupures » toujours présente, « Aucune coupure sur 60 jours » si vide ; chevron sur les lignes cliquables de l'Accueil, et lignes Freebox et Tapo cliquables (Freebox → Statistiques, Tapo → panneau V3.2-6) ; bouton « Tester la connexion » dans Réglages, résultat sous le champ concerné, sans enregistrer.
- [x] Tests et build ; commit `feat(app): V3.2-15 corrections de cohérence`.

### V3.2-16 : version 3.2 et vérification
**Durée estimée :** 30 à 45 min (dont la vérification sur le téléphone, faite hors de l'agent)
- [x] `versionName = "3.2"`, `versionCode = 5` ; section « Changements de la V3.2 » dans la spec ; `CLAUDE.md` (non versionné) : version 3.2.
- [x] `.\gradlew.bat testDebugUnitTest assembleDebug` et `pytest -v` verts ; `git grep` sans adresse privée, jeton ni topic.
- [ ] Sur le téléphone : test complet de `CLAUDE.md` (périmètre à confirmer avec l'utilisateur), plus TalkBack sur un sélecteur, une puce et une bande de jours, et le panneau Tapo. Tableau dans `verification-v3.md`, durée réelle de chaque tâche comparée à l'estimation.
- [ ] Commit `chore(app): V3.2-16 version 3.2 et vérification`. Ni merge ni push sans demander.

## Hors périmètre (repris de la revue, à décider plus tard)
Actions sur les appareils, test de débit actif, durée depuis le dernier redémarrage de la box, liste des appareils connectés, historique des valeurs d'une entité, widget d'écran d'accueil (Glance), `material-icons-extended`, notifications dans l'application.

## Corrections après vérification

Écarts G1 à G15 relevés sur le Galaxy S25 le 2026-12-11 (thème clair), décrits dans `doc/superpowers/verification-v3.md`, section « V3.2 : test complet sur le Galaxy S25 ». Mêmes contraintes globales que ci-dessus ; pas d'adb : l'utilisateur refait la vérification sur le téléphone. Une tâche = un commit, spec, plan et modèle de données mis à jour ensemble.

| Tâche | Écarts | Durée estimée |
| --- | --- | --- |
| V3.2-17 Accueil | G1, G2 | 10 à 15 min |
| V3.2-18 Couverture dans Statistiques et Détail | G3, G4, G5 | 15 à 25 min |
| V3.2-19 Légende et textes tronqués | G6, G7 | 10 à 15 min |
| V3.2-20 Navigation et clavier | G8, G12 | 10 à 15 min |
| V3.2-21 Agent : coupures après un redémarrage, cohérence des chiffres | G9, G10, G11 | 25 à 40 min |
| V3.2-22 Détails mineurs | G13, G14, G15 | 20 à 30 min |
| **Total** | | **environ 1 h 30 à 2 h 20** |

### V3.2-17 : Accueil (G1, G2)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/HomeScreen.kt`, `ui/Icons.kt`, spec.
- [x] G1 : sur un écran de 390 dp, le nom d'une ligne de Composants reste entier et son sous-titre peut passer sur 2 lignes (ou la pastille d'état devient plus compacte) ; plus de « Appareils T… » ni de « Ligne 1 Gb/s · tr… ».
- [x] G2 : la pastille « Réseau local » prend l'icône de maison au lieu du cadenas du VPN.
- [x] Build ; commit `feat(app): V3.2-17 Accueil sans texte tronqué`.

### V3.2-18 : couverture dans Statistiques et Détail (G3, G4, G5)
**Durée estimée :** 15 à 25 min
**Fichiers :** `ui/Format.kt`, `FormatTest.kt`, `ui/StatsScreen.kt`, `ui/EntityDetailScreen.kt`, spec.
- [x] Tests d'abord : la note de couverture compte les jours réellement mesurés de la bande (G4) ; quand la couverture est partielle, l'arrêt est rapporté aux jours mesurés, « ≈ 13 h 15 d'arrêt sur 2 j mesurés » (G5).
- [x] G3 : quand moins de 7 jours sont mesurés, la courbe se limite aux jours mesurés ou laisse place à un message ; solution retenue notée dans la spec (un message, seuil `speedChartMinDays` : 7, ou la moitié d'une période plus courte).
- [x] Tests et build ; commit `feat(app): V3.2-18 couverture comptée sur les jours mesurés`.

### V3.2-19 : légende et textes tronqués (G6, G7)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/Components.kt` (légende de `DayStrip`), `ui/StatsScreen.kt`, `ui/EntityDetailScreen.kt`, `strings.xml`, spec.
- [x] G6 : la légende dessine de vraies petites barres, dans les couleurs et formes des jours (disponible, coupure, sans mesure) ; plus de caractères ▮▄▁.
- [x] G7 : « N coupures · la plus longue : X » (À surveiller) et « durée · agent arrêté pendant la coupure » (Dernières coupures) tiennent sur 2 lignes au plus, sans être coupés.
- [x] Build ; commit `feat(app): V3.2-19 légende dessinée et textes entiers`.

### V3.2-20 : navigation et clavier (G8, G12)
**Durée estimée :** 10 à 15 min
**Fichiers :** `ui/MainNav.kt`, `ui/StatsScreen.kt`, `ui/EntitiesScreen.kt`, spec.
- [x] G8 : au retour du Détail ouvert depuis Statistiques, la position de défilement de Statistiques est conservée.
- [x] G12 : « Effacer la recherche » ferme le clavier et retire le focus du champ.
- [x] Build ; commit `feat(app): V3.2-20 position de Statistiques et clavier`.

### V3.2-21 : agent, coupures après un redémarrage et cohérence des chiffres (G9, G10, G11)
**Durée estimée :** 25 à 40 min
**Fichiers :** `agent/src/reseau_agent/…` (selon le diagnostic), `agent/tests/…`, modèle de données, spec.
- [x] G9, diagnostic (superpowers:systematic-debugging) : pour une entité déjà indisponible au démarrage de l'agent, la coupure en cours part de son `last_changed` (ou prolonge la coupure précédente), pas de l'heure de démarrage. Test pytest d'abord. Cause : au redémarrage, `_observe` ferme les coupures ouvertes en `agent_stopped` puis `_record_entities` en ouvrait une nouvelle à l'heure du cycle, sans lire `last_changed`. Correction : `EntityState.last_changed`, coupure rouverte si l'entité n'a pas changé d'état pendant l'arrêt, sinon nouvelle coupure à `last_changed`.
- [x] G10 (plus longue coupure 7 h 06 contre 7 h 44) et G11 (95,2 % dans la liste contre 94,8 % dans le Détail) : trouver la cause ; corriger si c'est une incohérence, sinon documenter dans la spec. G10, corrigé : `longest_outage_s` était limité au temps observé de l'entité (pannes de Home Assistant retirées), le Détail montre la durée brute ; il porte désormais sur la coupure limitée à la fenêtre. G11, voulu et documenté : la liste est lue à l'ouverture de l'onglet, le Détail à chaque ouverture ; une coupure en cours fait baisser le pourcentage entre les deux.
- [x] `pytest -v`, tests et build de l'app ; commit `fix(agent): V3.2-21 coupures après redémarrage et chiffres cohérents`. Ne pas redémarrer le service ni lancer `pip install` dans le dépôt principal : l'agent sera réinstallé après la fusion.

### V3.2-22 : détails mineurs (G13, G14, G15)
**Durée estimée :** 20 à 30 min
**Fichiers :** `ui/SettingsScreen.kt`, `ui/EntityDetailScreen.kt`, `EntityModel.kt`, `EntityModelTest.kt`, `ui/EntitiesScreen.kt`, `strings.xml`, spec.
- [x] G13 : l'offre Freebox utilise l'icône de la box ; la liste des 6 offres devient une ligne compacte qui ouvre un panneau (`ModalBottomSheet`), pour que « Connexion à l'agent » remonte.
- [x] G14 : les attributs bruts sans traduction connue sont regroupés à la fin, sous « Autres attributs » ; rien n'est masqué.
- [x] G15, test d'abord : deux entités au même nom affiché reçoivent un sous-libellé qui les distingue (appareil ou fin de l'`entity_id`).
- [x] Tests et build ; commit `feat(app): V3.2-22 détails mineurs`.
