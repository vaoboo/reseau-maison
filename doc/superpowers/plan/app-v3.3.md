# Application Android V3.3 : plan de réalisation (tablette)

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** rendre l'application agréable sur une Galaxy Tab S6 Lite **en paysage** (environ 1 333 × 800 dp), sans rien changer sur le Galaxy S25. Ticket Linear VAO-5 ; l'analyse qui fait foi est le commentaire « [BA] Analyse mise à jour » du ticket.

**Architecture :** une fonction pure `layoutFor(widthDp)` classe la largeur de la fenêtre (Compact < 600 dp, Medium 600 à 839 dp, Expanded ≥ 840 dp). `MainNav` la calcule à partir de `LocalConfiguration.current.screenWidthDp` et la fournit aux écrans par `LocalAppLayout`. En Compact, le code et le rendu sont ceux de la V3.2. En Medium et Expanded : rail de navigation à gauche, contenu centré à une largeur maximale. En Expanded : Accueil et Statistiques en deux colonnes, Entités et Détail côte à côte. La liste/détail réutilise l'état de la V3.2 : « une entité ouverte depuis Entités » reste `Screen.Detail` avec `detailFrom = Screen.Entities` ; en Expanded, cet état est simplement dessiné en deux panneaux. Le retour système garde donc la fonction `back` de la V3.2 : il ferme d'abord le détail (retour à `Screen.Entities`, liste sans sélection), puis revient à l'Accueil.

**Technique :** Kotlin, Jetpack Compose, Material 3 déjà présents (aucune nouvelle dépendance : ni `material3-window-size-class`, ni `material3-adaptive`). JUnit 4.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.3 : tablette ». **Modèles de données :** aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite) ; `doc/superpowers/specs/statistiques-modele-de-donnees.md` reste valable tel quel.

## Contraintes globales

- Ni merge ni push sans demander. Branche Linear `vaoboo/vao-5-rend-l-application-responsive-car-je-veux-la` (dossier principal, depuis `main`). Une tâche = un commit qui commence par « VAO-5 : ». Ne commiter que les fichiers de la tâche, ajoutés un par un : le dossier principal contient des changements de l'utilisateur non commités.
- Jamais `config.toml`, jeton, adresse privée de l'agent ni topic ntfy. Jamais `ui-captures/` ni `ui_preview.png`.
- Aucune nouvelle dépendance : rien dans `libs.versions.toml` ni dans les dépendances de `app/build.gradle.kts`.
- Lecture seule. Couleurs uniquement par `LocalAppColors`. Nouveaux textes dans `strings.xml`.
- Compact (Galaxy S25) : rendu identique à la V3.2. Toute adaptation est conditionnée à `layout != AppLayout.Compact`.
- Pas de verrouillage d'orientation dans le manifeste ; pas de mise en page dédiée au portrait de la tablette (Medium : rail et contenu centré seulement).
- Logique pure : test d'abord. Depuis `android\` : `.\gradlew.bat testDebugUnitTest assembleDebug` vert avant chaque commit.
- Pas d'adb pendant le développement : la vérification sur appareils (V3.3-8) attend l'étiquette `go-déploiement`.

## Durées estimées

| Tâche | Contenu | Durée estimée |
| --- | --- | --- |
| V3.3-1 | `layoutFor` + tests, largeur max. par écran | 10 à 15 min |
| V3.3-2 | Rail de navigation (Medium et Expanded), barre du bas en Compact | 15 à 25 min |
| V3.3-3 | Accueil en deux colonnes (Expanded), centré en Medium | 15 à 20 min |
| V3.3-4 | Statistiques : deux colonnes, hauteur du graphique | 15 à 25 min |
| V3.3-5 | Entités et Détail côte à côte + logique de retour testée | 30 à 45 min |
| V3.3-6 | Réglages et panneaux : largeur max. | 5 à 10 min |
| V3.3-7 | Version 3.3 / versionCode 6, spec, plan, `CLAUDE.md` | 10 à 15 min |
| V3.3-8 | Vérification : S25 (clair/sombre) + tablette paysage (clair/sombre) + rotation, compte rendu | 30 à 45 min |
| **Total** | | **environ 2 h 10 à 3 h 20** |

## Tâches

### V3.3-1 : classes de largeur et largeur maximale
**Durée estimée :** 10 à 15 min
**Fichiers :** nouveau `ui/AdaptiveLayout.kt`, test `ui/AdaptiveLayoutTest.kt`, `ui/MainNav.kt`, spec.
**Interfaces :** `enum class AppLayout { Compact, Medium, Expanded }` ; `fun layoutFor(widthDp: Int): AppLayout` ; `val LocalAppLayout` ; `fun contentMaxWidthDp(layout: AppLayout, screen: Screen, detailFrom: Screen): Int?` (null : pleine largeur).
- [x] Tests d'abord : 411 → Compact, 599 → Compact, 600 → Medium, 839 → Medium, 840 → Expanded, 1333 → Expanded. `contentMaxWidthDp` : Compact → null partout ; Medium → 840 (Accueil, Statistiques, Entités, Détail), 600 (Réglages) ; Expanded → 1 200 (Accueil, Statistiques), 840 (Détail ouvert depuis Statistiques), 600 (Réglages), null (Entités et Détail ouvert depuis Entités : deux panneaux).
- [x] Implémenter ; `MainNav` fournit `LocalAppLayout` et centre l'écran à sa largeur max. hors Compact. Tests et build ; commit.

### V3.3-2 : rail de navigation
**Durée estimée :** 15 à 25 min
**Fichiers :** `ui/MainNav.kt`, `ui/AdaptiveLayout.kt`, test, spec.
**Interfaces :** `fun usesRail(layout: AppLayout): Boolean` ; `fun navTab(layout: AppLayout, screen: Screen, detailFrom: Screen): Screen?` (onglet mis en évidence, null : pas de navigation visible).
- [x] Tests d'abord : rail en Medium et Expanded, pas en Compact. `navTab` : Accueil, Statistiques, Entités → eux-mêmes ; Détail depuis Entités → Entités en Expanded, null sinon ; Détail depuis Statistiques et Réglages → null.
- [x] Implémenter un rail maison de 80 dp (fond `navBar`, pastille 64 × 32 `primaryContainer` de l'onglet actif, libellés comme la barre du bas, rôle onglet), dans les marges système (haut et côté de départ). Pas de barre du bas hors Compact. Tests et build ; commit.

### V3.3-3 : Accueil en deux colonnes
**Durée estimée :** 15 à 20 min
**Fichiers :** `ui/HomeScreen.kt`, spec.
- [x] Découper le contenu en « résumé » (bannière + deux cartes) et « composants » (titre + carte + panneau Tapo), émis dans la même colonne en Compact et Medium (rendu V3.2).
- [x] Expanded : `Row` de deux colonnes de même largeur, résumé à gauche, composants à droite (titre aligné en haut). Tests et build ; commit.

### V3.3-4 : Statistiques en deux colonnes
**Durée estimée :** 15 à 25 min
**Fichiers :** `ui/StatsScreen.kt`, `ui/SpeedChart.kt`, spec.
**Interfaces :** `SpeedChart(..., height: Dp = 96.dp)` (le bas du tracé suit la hauteur).
- [ ] Expanded : sélecteur sur toute la largeur ; dessous, « Trafic descendant » à gauche, « Disponibilité, jour par jour » et « À surveiller » à droite ; graphique et message « trop peu de jours » de 160 dp. Compact et Medium inchangés (96 dp, une colonne). Tests et build ; commit.

### V3.3-5 : Entités et Détail côte à côte
**Durée estimée :** 30 à 45 min
**Fichiers :** `ui/AdaptiveLayout.kt`, test, `ui/MainNav.kt`, `ui/EntitiesScreen.kt`, `ui/EntityDetailScreen.kt`, `strings.xml`, spec.
**Interfaces :** `fun isListDetail(layout: AppLayout, screen: Screen, detailFrom: Screen): Boolean` ; `fun paneSelection(layout: AppLayout, screen: Screen, detailFrom: Screen, selectedId: String?): String?`.
- [ ] Tests d'abord : `isListDetail` vrai seulement en Expanded, sur Détail ouvert depuis Entités ; en Expanded avec une entité choisie, `back` mène à Entités et `paneSelection` y vaut null (le retour efface d'abord la sélection) ; sans sélection, `back(Entities)` mène à l'Accueil comme en V3.2 ; Détail ouvert depuis Statistiques en Expanded : plein écran, retour à Statistiques.
- [ ] Implémenter : liste à gauche (380 dp), détail à droite sans flèche « Retour », ligne choisie sur fond `primaryContainer` (sémantique « sélectionné »), message « Choisis une entité » sans sélection. Rotation : l'état (écran, entité) est celui de la V3.2, donc gardé ; en portrait, l'entité choisie s'affiche en plein écran. Tests et build ; commit.

### V3.3-6 : Réglages et panneaux
**Durée estimée :** 5 à 10 min
**Fichiers :** `ui/AdaptiveLayout.kt`, `ui/DaySheet.kt`, `ui/TapoSheet.kt`, `ui/SettingsScreen.kt`, spec.
- [ ] Réglages centré à 600 dp (déjà par `contentMaxWidthDp`). Panneaux : `sheetMaxWidth = SHEET_MAX_WIDTH` (640 dp) explicite pour les trois `ModalBottomSheet` ; sans effet sous 640 dp (S25). Tests et build ; commit.

### V3.3-7 : version 3.3 et documents
**Durée estimée :** 10 à 15 min
**Fichiers :** `app/build.gradle.kts`, spec, ce plan, `CLAUDE.md` (non versionné).
- [ ] `versionName = "3.3"`, `versionCode = 6`. Spec et plan complétés. `CLAUDE.md` : version 3.3, tablette comme deuxième cible en paysage, `-s <série>` dans les commandes adb et les fonctions de test.
- [ ] Tests et build ; commit.

### V3.3-8 : vérification sur appareils
**Durée estimée :** 30 à 45 min
- [ ] Après l'étiquette `go-déploiement` : test complet de `CLAUDE.md` sur le S25 (clair puis sombre), puis sur la tablette en paysage (clair puis sombre), et une rotation paysage → portrait → paysage. Tableau « écran × appareil × thème » dans `doc/superpowers/verification-v3.md`.
