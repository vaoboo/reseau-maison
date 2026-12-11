# Application Android V3.4 : plan de réalisation (grandes polices et corrections de la tablette)

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** corriger les défauts trouvés au test de la V3.3 sur la Galaxy Tab S6 Lite (police système 1,3 en gras), sans rien changer au rendu du Galaxy S25. La V3.4 (versionName 3.4, versionCode 7) regroupe, dans cet ordre, les tickets Linear VAO-7, VAO-6, VAO-8, VAO-10 et VAO-9. Pour chaque ticket, l'analyse qui fait foi est le commentaire « [BA] Analyse » du ticket.

**Architecture :** une règle commune « Grandes polices » (R1 à R5), posée par VAO-7 dans la spec, s'applique à tous les textes touchés par la série. Chaque ticket a sa branche Linear, partie de `main`, et sa section ci-dessous.

**Technique :** Kotlin, Jetpack Compose, Material 3 déjà présents (BOM 2026.06.01). Aucune nouvelle dépendance. JUnit 4.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.4 ». **Modèles de données :** aucun modèle de données ne change pour VAO-7, VAO-8 ni VAO-10 (ni l'agent, ni son API, ni la base SQLite) ; `doc/superpowers/specs/statistiques-modele-de-donnees.md` reste valable tel quel. Les tickets suivants indiqueront s'ils en changent un.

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
| VAO-6 | | Voir l'analyse BA du ticket (à détailler au démarrage) | selon l'analyse |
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
| VAO-9 | | Voir l'analyse BA du ticket (à détailler au démarrage) | selon l'analyse |
| **Total** | | VAO-7 (1 h 20), VAO-8 (1 h 55) et VAO-10 (1 h 30) ; les autres tickets s'ajoutent à leur démarrage | **4 h 45** |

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

## VAO-6

À détailler au démarrage du ticket, d'après le commentaire « [BA] Analyse » de VAO-6.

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
- [ ] `EntityRowItem` prend ses couleurs dans `entityRowInks(selected, down, pct)` : titre, état (et identifiant d'homonyme), pourcentage et « 60 jours » ; pastille avec liseré si la ligne est choisie. Les couleurs de pastille ne changent pas (`errorContainer` / `onErrorContainer` si indisponible).
- [ ] Aperçus clair et sombre, à l'échelle de police 1,3 sur 420 dp (R5) : ligne choisie disponible, ligne choisie indisponible, ligne non choisie.
- [ ] Tests et build ; commit.

### VAO-10-5 : vérification sur appareils (testeur)
**Durée estimée :** 25 min
- [ ] Tablette en paysage, clair et sombre, ligne choisie : chaque texte (nom, état, pourcentage, « 60 jours ») a un contraste d'au moins 4,5 pour 1 avec le fond, mesuré sur la capture.
- [ ] La ligne choisie reste nettement distincte ; une entité indisponible choisie reste repérable (texte « Indisponible depuis … » et pastille rouge cerclée) ; une entité disponible choisie garde une pastille visible.
- [ ] Lignes non choisies et S25 : identiques à la V3.4 de VAO-8 (captures comparées).

## VAO-9

À détailler au démarrage du ticket, d'après le commentaire « [BA] Analyse » de VAO-9. Applique la règle « Grandes polices » (R1 à R5) de la spec.
