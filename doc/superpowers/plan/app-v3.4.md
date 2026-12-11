# Application Android V3.4 : plan de réalisation (grandes polices et corrections de la tablette)

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** corriger les défauts trouvés au test de la V3.3 sur la Galaxy Tab S6 Lite (police système 1,3 en gras), sans rien changer au rendu du Galaxy S25. La V3.4 (versionName 3.4, versionCode 7) regroupe, dans cet ordre, les tickets Linear VAO-7, VAO-8, VAO-10, VAO-11 (agent), VAO-6 et VAO-9 (ordre revu par l'analyse de VAO-6 : VAO-6 attend l'agent de VAO-11 et part de la ligne d'entité de VAO-8 et VAO-10). Pour chaque ticket, l'analyse qui fait foi est le commentaire « [BA] Analyse » du ticket.

**Architecture :** une règle commune « Grandes polices » (R1 à R5), posée par VAO-7 dans la spec, s'applique à tous les textes touchés par la série. Chaque ticket a sa branche Linear, partie de `main`, et sa section ci-dessous.

**Technique :** Kotlin, Jetpack Compose, Material 3 déjà présents (BOM 2026.06.01). Aucune nouvelle dépendance. JUnit 4.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.4 ». **Modèles de données :** aucun modèle de données ne change pour VAO-7, VAO-8, VAO-10 ni VAO-9 (ni l'agent, ni son API, ni la base SQLite). VAO-11 ajoute à `/entities` les champs `device_id`, `device_name` et `devices_known` (spec, tableau des sources) ; VAO-6 les lit dans le modèle de l'application (`Entity`, champs facultatifs), noté dans `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md`. La base SQLite ne change pas.

## Contraintes globales

- Ni merge ni push sans demander. Une tâche = un commit qui commence par l'identifiant du ticket (« VAO-7 : … »). Ne commiter que les fichiers de la tâche, ajoutés un par un : le dossier principal contient des changements de l'utilisateur non commités.
- Jamais `config.toml`, jeton, adresse privée de l'agent ni topic ntfy. Jamais `ui-captures/` ni `ui_preview.png`.
- Aucune nouvelle dépendance : rien dans `libs.versions.toml` ni dans les dépendances de `app/build.gradle.kts`.
- Lecture seule. Couleurs uniquement par `LocalAppColors`. Nouveaux textes dans `strings.xml`.
- Compact (Galaxy S25, police 1,0) : rendu identique à la V3.3.
- Logique pure : test d'abord. Depuis `android\` : `.\gradlew.bat testDebugUnitTest assembleDebug` vert avant chaque commit.
- Pas d'adb pendant le développement : la vérification sur appareils est faite par le testeur, puis le déploiement attend l'étiquette `go-déploiement`.
- Ne pas changer `font_scale` sur le S25 sans l'accord de l'utilisateur.

## Durées estimées

| Ticket | Tâche | Contenu | Durée estimée |
| --- | --- | --- | --- |
| VAO-7 | VAO-7-1 | Plan V3.4, spec (règle « Grandes polices » R1 à R5) | 20 min |
| VAO-7 | VAO-7-2 | `NavItem` : une ligne, taille automatique 12 → 10 sp, aperçu à 1,3 | 30 min |
| VAO-7 | VAO-7-3 | Version 3.4 / versionCode 7 | 5 min |
| VAO-7 | VAO-7-4 | Vérification tablette (clair, sombre, portrait, paysage) et S25 (testeur) | 25 min |
| VAO-8 | VAO-8-1 | Section VAO-8 du plan, spec (§Entités, §tablette, §V3.4) | 15 min |
| VAO-8 | VAO-8-2 | `ListRow` : paramètre facultatif `idLine` (une ligne, points de suspension au milieu), aperçu à 1,3 | 40 min |
| VAO-8 | VAO-8-3 | `EntityRowItem` : identifiant sur sa ligne, état sur 2 lignes au plus (`entityRowText`, test d'abord) | 20 min |
| VAO-8 | VAO-8-4 | `LIST_PANE_WIDTH_DP` à 420, test associé | 10 min |
| VAO-8 | VAO-8-5 | Vérification tablette (paysage et portrait, clair et sombre) et S25 (testeur) | 30 min |
| VAO-10 | VAO-10-1 | Section VAO-10 du plan, spec (§tablette, §V3.4) | 10 min |
| VAO-10 | VAO-10-2 | Encres de la ligne d'entité (`entityRowInks`, test d'abord, contraste des jetons) | 20 min |
| VAO-10 | VAO-10-3 | `IconBadge` : liseré `surface` de 2 dp facultatif ; `ListRow` : couleur du titre facultative ; aperçu | 15 min |
| VAO-10 | VAO-10-4 | `EntityRowItem` : ligne choisie en `onPrimaryContainer`, pastille à liseré ; aperçus clair et sombre | 20 min |
| VAO-10 | VAO-10-5 | Vérification tablette (paysage, clair et sombre, contraste mesuré) et S25 (testeur) | 25 min |
| VAO-11 | | Agent : appareil Home Assistant dans `/entities` (plan `agent-appareils-vao-11.md`) | 2 h 35 |
| VAO-6 | VAO-6-1 | Section VAO-6 du plan, ordre de la série, spec, modèle de données | 25 min |
| VAO-6 | VAO-6-2 | `Entity` et réponse de `/entities`, champs facultatifs (test d'abord) | 25 min |
| VAO-6 | VAO-6-3 | Filtres combinés, puces de type, compteurs (tests d'abord) | 1 h |
| VAO-6 | VAO-6-4 | Groupes par appareil, nom court, homonymes par groupe, repli par type (tests d'abord) | 1 h |
| VAO-6 | VAO-6-5 | Puce par défaut Indisponibles, « Voir tout », retour du Détail, messages vides (tests d'abord) | 30 min |
| VAO-6 | VAO-6-6 | Écran : puces, séparateur, en-têtes, tablette, aperçus à 1,0 et 1,3, `strings.xml` | 1 h |
| VAO-6 | VAO-6-7 | Vérification S25 et tablette, clair et sombre (testeur) | 40 min |
| VAO-9 | VAO-9-1 | Section VAO-9 du plan, spec (§Détail point 4, §V3.4) | 10 min |
| VAO-9 | VAO-9-2 | Fonction pure `attributeLayout` (côte à côte / deux étages), tests d'abord | 25 min |
| VAO-9 | VAO-9-3 | `AttributeRows` : nom jusqu'à 50 % de la ligne, sinon deux étages ; aperçus à 1,0 et 1,3 | 35 min |
| VAO-9 | VAO-9-4 | Vérification tablette (paysage et portrait) et S25 (testeur) | 20 min |
| **Total** | | VAO-7 (1 h 20), VAO-8 (1 h 55), VAO-10 (1 h 30), VAO-11 (2 h 35), VAO-6 (5 h 20) et VAO-9 (1 h 30) | **14 h 10** |

## VAO-7 : « Statistiques » coupé au milieu du mot dans le rail

Branche `vaoboo/vao-7-rail-de-navigation-statistiques-coupe-au-milieu`. Cause : dans `ui/MainNav.kt`, le `Text(label, fontSize = 12.sp)` de `NavItem` n'a ni `maxLines` ni `softWrap = false` ; dans le rail de 80 dp, à 1,3 en gras, « Statistiques » demande environ 105 à 110 dp et passe à la ligne au milieu du mot.

### VAO-7-1 : plan et spec
**Durée estimée :** 20 min
**Fichiers :** ce plan (nouveau), `doc/superpowers/specs/app-v3-design.md`.
- [x] Créer ce plan commun à la V3.4 (une section par ticket, durées, total).
- [x] Spec : section « Changements de la V3.4 », sous-section « Grandes polices » avec les règles R1 à R5, et la correction du rail. Aucun modèle de données ne change : le noter.
- [x] Tests et build ; commit.

### VAO-7-2 : libellés de navigation sur une ligne
**Durée estimée :** 30 min
**Fichiers :** `ui/MainNav.kt`, nouveau test `ui/NavLabelTest.kt`, spec.
**Interfaces :** `const val NAV_LABEL_MAX_SP = 12`, `const val NAV_LABEL_MIN_SP = 10`, `const val NAV_LABEL_STEP_SP = 1` (dans `MainNav.kt`).
- [x] Test d'abord : les bornes de la taille automatique respectent R4 (12 sp au plus, 10 sp au moins, pas positif qui atteint 10 depuis 12).
- [x] `NavItem` (commun au rail et à la barre du bas) : `maxLines = 1`, `softWrap = false`, `overflow = TextOverflow.Ellipsis`, `autoSize = TextAutoSize.StepBased(10.sp, 12.sp, 1.sp)` (fourni par Compose Foundation, sans nouvelle dépendance), libellé centré et contenu dans la largeur de l'élément (rail : 80 dp). À 1,0, les libellés tiennent déjà à 12 sp : rendu du S25 inchangé.
- [x] Aperçu Compose du rail et de la barre du bas à l'échelle de police 1,3 (`fontScale = 1.3f`), clair et sombre.
- [x] Tests et build ; commit.

### VAO-7-3 : version 3.4
**Durée estimée :** 5 min
**Fichiers :** `app/build.gradle.kts`, spec, ce plan.
- [x] `versionName = "3.4"`, `versionCode = 7` (premier ticket de la série). « À propos » affiche 3.4 (lu dans le paquet).
- [x] Tests et build ; commit.

### VAO-7-4 : vérification sur appareils (testeur)
**Durée estimée :** 25 min
- [ ] Tablette, police 1,3 en gras, portrait et paysage, clair et sombre : « Accueil », « Statistiques » et « Entités » tiennent chacun sur une ligne, dans les 80 dp du rail, zone tactile d'au moins 48 dp (56 dp de haut).
- [ ] S25 (police 1,0) : barre du bas identique à la V3.3 (capture comparée).

## VAO-8 : Entités (tablette), durée d'indisponibilité tronquée et identifiants coupés

Branche `vaoboo/vao-8-entites-tablette-duree-dindisponibilite`, partie de la branche de VAO-7 (pour garder ce plan et la version 3.4). Applique la règle « Grandes polices » (R1 à R3, R5) de la spec. Cause : dans `ui/EntitiesScreen.kt`, `EntityRowItem` met l'identifiant d'un homonyme et l'état dans un seul sous-titre (`"$hint · $state"`) qui passe à la ligne n'importe où ; sans homonyme, l'état tient sur 1 ligne et « Indisponible depuis 5 h 37 » perd la durée à 1,3 en gras ; la liste ne fait que 380 dp en Expanded. Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite).

### VAO-8-1 : plan et spec
**Durée estimée :** 15 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md`.
- [x] Détailler cette section (tâches, durées, total).
- [x] Spec : §Entités (ligne d'entité et homonymes), §tablette (liste à 420 dp), §V3.4 (sous-section VAO-8).
- [x] Tests et build ; commit.

### VAO-8-2 : ligne d'identifiant séparée dans `ListRow`
**Durée estimée :** 40 min
**Fichiers :** `ui/Components.kt`.
**Interface :** nouveau paramètre facultatif `idLine: String? = null` de `ListRow`, placé entre le titre et le sous-titre. Valeur par défaut `null` : Accueil, Statistiques, Réglages, Détail et panneaux ne changent pas.
- [x] `idLine` non nul : une ligne 14/20 dans la couleur du sous-titre, `maxLines = 1`, `softWrap = false`, `overflow = TextOverflow.MiddleEllipsis` (R1, fourni par Compose UI, sans nouvelle dépendance). La ligne devient extensible (hauteur minimale `height`, marge verticale de 8 dp), comme avec `subtitleMaxLines > 1`.
- [x] Aperçu Compose à l'échelle de police 1,3 (R5), clair et sombre, sur 380 dp de large : ligne indisponible, ligne d'homonyme à identifiant long.
- [x] Tests et build ; commit.

### VAO-8-3 : ligne d'entité
**Durée estimée :** 20 min
**Fichiers :** nouveau `ui/EntityRowText.kt`, nouveau test `ui/EntityRowTextTest.kt`, `ui/EntitiesScreen.kt`.
**Interface :** `data class EntityRowText(val idLine: String?, val state: String, val stateMaxLines: Int)`, `fun entityRowText(hint: String?, state: String): EntityRowText`, `const val ENTITY_STATE_MAX_LINES = 2`.
- [x] Test d'abord : sans homonyme, pas de ligne d'identifiant ; avec homonyme, l'identifiant est seul sur sa ligne et l'état ne le contient pas ; l'état tient sur 2 lignes au plus (R2 : la durée n'est plus coupée à 1,3).
- [x] `EntityRowItem` passe `idLine`, `subtitle` et `subtitleMaxLines` depuis `entityRowText`. Ligne d'au moins 64 dp, qui grandit si besoin. Couleurs inchangées (`onErrorContainer` pour une entité indisponible, sinon `onSurfaceVariant`).
- [x] Tests et build ; commit.

### VAO-8-4 : liste à 420 dp en Expanded
**Durée estimée :** 10 min
**Fichiers :** `ui/AdaptiveLayout.kt`, `ui/ListDetailTest.kt`.
- [x] Test d'abord : `LIST_PANE_WIDTH_DP` vaut 420 et, sur la tablette en paysage (environ 1 333 dp, rail de 80 dp), le détail garde au moins 600 dp.
- [x] `LIST_PANE_WIDTH_DP = 420`.
- [x] Tests et build ; commit.

### VAO-8-5 : vérification sur appareils (testeur)
**Durée estimée :** 30 min
- [ ] Tablette en paysage, police 1,3 en gras, clair et sombre : chaque ligne indisponible montre la durée en entier ; aucun identifiant coupé au milieu du mot ; liste à 420 dp, détail d'au moins 600 dp.
- [ ] Tablette en portrait : liste centrée lisible, rien de coupé au milieu d'un mot.
- [ ] S25 (police 1,0) : liste identique à la V3.3, sauf les lignes d'homonymes (identifiant sur sa propre ligne au-dessus de l'état). Lignes d'au moins 64 dp, contraste inchangé.

## VAO-10 : Entités (tablette, thème sombre), ligne choisie peu lisible

Branche `vaoboo/vao-10-entites-tablette-theme-sombre-pourcentage-et`, partie de la branche de VAO-8 (pour garder ce plan, la version 3.4 et la ligne d'entité de VAO-8). Solution retenue par le BA : piste 1 de la revue, **sans nouveau jeton de thème**. Cause : dans `ui/EntitiesScreen.kt`, `EntityRowItem` pose le fond `primaryContainer` sur la ligne choisie sans changer la couleur des textes ni de la pastille : en sombre, le pourcentage `error` et la pastille `errorContainer` se lisent mal sur le bleu ; en clair comme en sombre, la pastille d'une entité disponible (fond `primaryContainer`) disparaît dans le fond de la ligne. Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite). Pas de ligne choisie en Compact : le S25 ne change pas.

### VAO-10-1 : plan et spec
**Durée estimée :** 10 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md`.
- [x] Détailler cette section (tâches, durées, total).
- [x] Spec : §tablette (ligne choisie), §V3.4 (sous-section VAO-10).
- [x] Tests et build ; commit.

### VAO-10-2 : encres de la ligne d'entité
**Durée estimée :** 20 min
**Fichiers :** nouveau `ui/EntityRowInks.kt`, nouveau test `ui/EntityRowInksTest.kt`, `ui/Thresholds.kt`.
**Interface :** `enum class Ink { OnSurface, OnSurfaceVariant, OnPrimaryContainer, OnErrorContainer, Warning, Error }`, `fun Ink.color(c: AppColors): Color`, `fun pctInk(pct: Double?): Ink`, `data class EntityRowInks(val title: Ink, val state: Ink, val pct: Ink, val period: Ink, val badgeRing: Boolean)`, `fun entityRowInks(selected: Boolean, down: Boolean, pct: Double?): EntityRowInks`.
- [x] Test d'abord : ligne non choisie identique à la V3.3 (titre `onSurface`, état `onErrorContainer` si indisponible sinon `onSurfaceVariant`, pourcentage selon les seuils, « 60 jours » `onSurfaceVariant`, pas de liseré) ; ligne choisie : les quatre textes en `onPrimaryContainer` et liseré de pastille ; `onPrimaryContainer` sur `primaryContainer` a un contraste d'au moins 4,5 pour 1 en clair et en sombre.
- [x] `pctColor` passe par `pctInk` (mêmes seuils, même rendu).
- [x] Tests et build ; commit.

### VAO-10-3 : liseré de pastille et couleur du titre
**Durée estimée :** 15 min
**Fichiers :** `ui/Components.kt`.
**Interfaces :** `IconBadge(..., ring: Boolean = false)` : liseré de 2 dp en `surface` autour du disque (taille totale inchangée) ; `ListRow(..., titleColor: Color = onSurface)`. Valeurs par défaut : Accueil, Statistiques, Réglages, Détail et panneaux ne changent pas.
- [x] `IconBadge` et `ListRow` : paramètres facultatifs.
- [x] Aperçu de la pastille avec liseré sur fond `primaryContainer`, clair et sombre.
- [x] Tests et build ; commit.

### VAO-10-4 : ligne choisie
**Durée estimée :** 20 min
**Fichiers :** `ui/EntitiesScreen.kt`.
- [x] `EntityRowItem` prend ses couleurs dans `entityRowInks(selected, down, pct)` : titre, état (et identifiant d'homonyme), pourcentage et « 60 jours » ; pastille avec liseré si la ligne est choisie. Les couleurs de pastille ne changent pas (`errorContainer` / `onErrorContainer` si indisponible).
- [x] Aperçus clair et sombre, à l'échelle de police 1,3 sur 420 dp (R5) : ligne choisie disponible, ligne choisie indisponible, ligne non choisie.
- [x] Tests et build ; commit.

### VAO-10-5 : vérification sur appareils (testeur)
**Durée estimée :** 25 min
- [ ] Tablette en paysage, clair et sombre, ligne choisie : chaque texte (nom, état, pourcentage, « 60 jours ») a un contraste d'au moins 4,5 pour 1 avec le fond, mesuré sur la capture.
- [ ] La ligne choisie reste nettement distincte ; une entité indisponible choisie reste repérable (texte « Indisponible depuis … » et pastille rouge cerclée) ; une entité disponible choisie garde une pastille visible.
- [ ] Lignes non choisies et S25 : identiques à la V3.4 de VAO-8 (captures comparées).

## VAO-11 : appareil Home Assistant dans `/entities` (agent)

Branche `vaoboo/vao-11-agent-appareil-home-assistant-dans-entities`, fusionnée dans `main` (PR #9) et redéployée sur le PC. Plan propre : `doc/superpowers/plan/agent-appareils-vao-11.md`. Chaque entité de `/entities` porte `device_id` et `device_name`, la réponse porte `devices_known` (spec, §« Appareil Home Assistant dans `/entities` »). Juste après un redémarrage de l'agent, le premier `/entities` peut avoir `devices_known: false` (VAO-12) : l'application garde alors les groupes par type.

## VAO-6 : Entités, puce « Indisponibles » par défaut, filtres combinés, groupes par appareil

Branche `vaoboo/vao-6-dans-entite-filtre-par-defaut-les-entites`, partie de la branche de VAO-10 (ce plan, la version 3.4, la ligne d'entité de VAO-8 et VAO-10), avec `main` fusionné dedans (VAO-11). L'analyse qui fait foi est le commentaire « [BA] Analyse mise à jour » du ticket (regroupement par appareil, variante B ; filtres validés par l'utilisateur). Applique la règle « Grandes polices » (R1 à R5). **Le modèle de l'application change** (`Entity` : `deviceId`, `deviceName` ; réponse : `devicesKnown`, tous facultatifs) ; l'agent, la base SQLite et `/stats` ne changent pas dans ce ticket.

### VAO-6-1 : plan et spec
**Durée estimée :** 25 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md`, `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md`.
- [x] Détailler cette section (tâches, durées, total) et remettre l'ordre de la série : VAO-7, VAO-8, VAO-10, VAO-11, VAO-6, VAO-9.
- [x] Spec : §Entités (puces, groupes, nom court, messages vides, ouverture), tableau des sources, §V3.4 (sous-section VAO-6).
- [x] Modèle de données : champs facultatifs de `/entities` côté application.
- [x] Tests et build ; commit.

### VAO-6-2 : `Entity` et réponse de `/entities`
**Durée estimée :** 25 min
**Fichiers :** `ApiClient.kt`, `EntityListViewModel.kt`, `ApiClientTest.kt`.
**Interfaces :** `Entity(..., deviceId: String? = null, deviceName: String? = null)` (`device_id`, `device_name`) ; `data class EntitiesResponse(val entities: List<Entity>, val devicesKnown: Boolean = false)` (`devices_known`) ; `AgentApi.entities(): ApiResult<EntitiesResponse>`.
- [x] Test d'abord : JSON ancien (sans les champs) → `null` et `devicesKnown` faux ; JSON nouveau → valeurs lues ; `device_id`/`device_name` à `null` ; `devices_known: false`.
- [x] `EntityListState.Data(rows, devicesKnown = false)`.
- [x] Tests et build ; commit.

### VAO-6-3 : filtres combinés, puces de type et compteurs
**Durée estimée :** 1 h
**Fichiers :** `EntityModel.kt`, `EntityModelTest.kt`, `EntityListViewModelTest.kt`.
**Interfaces :** `enum class Availability { All, Unavailable, Available }` ; `data class EntityFilter(val availability: Availability = Availability.All, val type: String? = null)` avec `EntityFilter.All` et `EntityFilter.Unavailable` ; `const val BUTTONS_TYPE`, `OTHERS_DOMAIN` ; `data class TypeChip(val type: String, val label: String)` ; `fun typeChips(rows): List<TypeChip>` ; `fun matchesType(row, type, chips): Boolean` ; `data class AvailabilityCounts(val unavailable: Int, val available: Int)` ; `fun availabilityCounts(rows, type, chips)` ; `fun EntityFilter.toggleAvailability(a)` ; `fun EntityFilter.toggleType(t)` ; `filterRows(rows, filter, query, index, chips)`.
- [x] Test d'abord : ordre des puces (Boutons = `button` + `input_button`, Volets = `cover`, Détecteurs = `binary_sensor`, chacune seulement s'il en existe ; puis les 3 types les plus fréquents parmi les autres, à égalité par nom ; puis Autres s'il reste des types) ; combinaison disponibilité × type ; « Autres » ; compteurs qui suivent le type et pas la recherche ; toucher une puce cochée la décoche ; « Toutes » efface les deux familles.
- [x] Remplacer `domainChips` et `unavailableCount`.
- [x] Tests et build ; commit.

### VAO-6-4 : groupes par appareil, nom court, repli par type
**Durée estimée :** 1 h
**Fichiers :** `EntityModel.kt`, `EntityModelTest.kt`.
**Interfaces :** `data class GroupedRow(val row: EntityRow, val title: String, val hint: String?)` ; `data class EntityGroup(val key: String, val label: String, val rows: List<GroupedRow>)` ; `fun shortName(name: String, device: String): String` ; `fun groupRows(rows, devicesKnown, noDeviceLabel): List<EntityGroup>` ; `fun filterGroups(groups, keep: (EntityRow) -> Boolean): List<EntityGroup>` ; `homonymHints(entities, nameOf)`.
- [x] Test d'abord : groupes par `device_id`, en-tête du nom d'appareil, ordre alphabétique sans accents ni casse puis `device_id`, « Sans appareil » en dernier ; nom court (préfixe suivi d'une espace ou d'un séparateur, majuscule, nom complet s'il ne reste rien ou si le nom ne commence pas par l'appareil) ; lignes triées par nom court ; homonymes calculés sur le nom court dans chaque groupe ; `devicesKnown` faux → groupes par type comme en V3.3 ; groupes vides retirés après filtre.
- [x] Remplacer `groupRowsByDomain`.
- [x] Tests et build ; commit.

### VAO-6-5 : puce par défaut, « Voir tout », retour du Détail
**Durée estimée :** 30 min
**Fichiers :** `EntityListViewModel.kt`, `ui/MainNav.kt`, `EntityListViewModelTest.kt`, `EntityModel.kt`.
**Interfaces :** `loadForOpening(opening, filter = EntityFilter.Unavailable)` ; `fun emptyListMessage(filter, query): EmptyMessage` (`NoUnavailable` ou `NoMatch`).
- [x] Test d'abord : chaque nouvelle ouverture remet Indisponibles (sans type) et vide la recherche ; même ouverture (retour du Détail, rotation) garde puces et recherche ; message vide « Aucune entité indisponible » (Indisponibles, sans recherche) sinon « Aucune entité ne correspond ».
- [x] `MainNav` : ouverture de l'onglet et « Voir tout » sur Indisponibles.
- [x] Tests et build ; commit.

### VAO-6-6 : écran Entités
**Durée estimée :** 1 h
**Fichiers :** `ui/EntitiesScreen.kt`, `res/values/strings.xml`.
- [x] Rangée de puces : Toutes · Indisponibles · N · Disponibles · M | séparateur vertical `outlineVariant` | puces de type. Toucher une puce cochée la décoche.
- [x] En-têtes « Appareil · N » (titre, une ligne avec points de suspension, R1) ; lignes au nom court ; repli par type.
- [x] Messages vides ; tablette : ligne choisie surlignée seulement si elle est dans la liste filtrée, le détail reste affiché sinon.
- [x] Aperçus à 1,0 et 1,3, clair et sombre (R5).
- [x] Tests et build ; commit.

### VAO-6-7 : vérification sur appareils (testeur)
**Durée estimée :** 40 min
- [ ] S25 et tablette (portrait, paysage), clair et sombre, police 1,0 et 1,3 : ouverture sur Indisponibles, puces dans l'ordre, filtres combinés, groupes par appareil, noms courts, aucun texte coupé, zones tactiles d'au moins 48 dp.
- [ ] Juste après un redémarrage de l'agent (`devices_known: false`) : groupes par type, pas d'erreur.

## VAO-9 : Détail, carte « Attributs », nom d'attribut coupé au milieu du mot

Branche `vaoboo/vao-9-detail-carte-attributs-nom-dattribut-coupe-au`, partie de la branche de VAO-6 (ce plan, la version 3.4). L'analyse qui fait foi est le commentaire « [BA] Analyse » du ticket. Applique la règle « Grandes polices » (R1, R2, R3, R5). Cause : dans `ui/EntityDetailScreen.kt`, `AttributeRows` plafonne le nom à 140 dp (`widthIn(max = 140.dp)`) sans `maxLines` ; à 1,3 en gras, « supported_features » passe à la ligne au milieu du mot (« supported_featu / res »), même dans un panneau de plus de 600 dp. Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application).

### VAO-9-1 : plan et spec
**Durée estimée :** 10 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md`.
- [x] Détailler cette section (tâches, durées, total).
- [x] Spec : §Détail point 4 (mise en page des lignes d'attributs), §V3.4 (sous-section VAO-9). Aucun modèle de données ne change : le noter.
- [x] Tests et build ; commit.

### VAO-9-2 : choix « côte à côte / deux étages »
**Durée estimée :** 25 min
**Fichiers :** `ui/EntityDetailLabels.kt`, `ui/EntityDetailLabelsTest.kt`.
**Interfaces :** `const val ATTRIBUTE_LABEL_MAX_FRACTION = 0.5f` ; `enum class AttributeLayout { SideBySide, Stacked }` ; `fun attributeLayout(labelWidth: Int, rowWidth: Int): AttributeLayout` (largeurs en pixels, nom mesuré sur une ligne).
- [ ] Test d'abord : nom plus étroit que 50 % de la ligne → côte à côte ; exactement 50 % → côte à côte ; plus large → deux étages ; ligne de largeur nulle ou négative → deux étages ; nom vide → côte à côte.
- [ ] Implémenter.
- [ ] Tests et build ; commit.

### VAO-9-3 : lignes d'attributs
**Durée estimée :** 35 min
**Fichiers :** `ui/EntityDetailScreen.kt`.
- [ ] `AttributeRows` (attributs connus et « Autres attributs ») : chaque ligne mesure son nom sur une ligne (`rememberTextMeasurer`, résultat gardé par `remember` pour le nom, le style et la largeur) et lit sa largeur (`BoxWithConstraints`).
- [ ] Côte à côte : nom sur une ligne (`maxLines = 1`, `softWrap = false`, R1), largeur selon le contenu jusqu'à 50 % (R3), valeur à droite sur le reste, 3 lignes au plus, points de suspension.
- [ ] Deux étages : nom sur sa propre ligne (une ligne, points de suspension à la fin s'il dépasse même la largeur totale), valeur dessous, alignée à droite, 3 lignes au plus (R2).
- [ ] Lignes d'au moins 44 dp (valeur V3.3), marge verticale de 8 dp, séparateurs inchangés ; couleurs `onSurfaceVariant` et `onSurface` de `LocalAppColors`.
- [ ] Aperçus de la carte « Attributs » à 1,0 (390 dp) et 1,3 (390 dp et 600 dp), clair et sombre (R5).
- [ ] Tests et build ; commit.

### VAO-9-4 : vérification sur appareils (testeur)
**Durée estimée :** 20 min
- [ ] Tablette, paysage et portrait, police 1,3 en gras : aucun nom d'attribut coupé au milieu du mot ; en paysage, « Dernier changement » et « supported_features » tiennent chacun sur une ligne, à côté de leur valeur.
- [ ] Un nom plus large que 50 % de la ligne passe sur sa propre ligne, valeur dessous ; les valeurs longues (« Alarme (alarm_control_panel) ») restent lisibles, alignées à droite, sur 3 lignes au plus.
- [ ] S25 (police 1,0) : aucun texte coupé, pas de régression (les noms qui passaient à la ligne entre 140 dp et 50 % de la ligne tiennent maintenant sur une ligne : amélioration voulue).
