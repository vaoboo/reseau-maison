# Application Android V3.4 : plan de réalisation (grandes polices et corrections de la tablette)

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** corriger les défauts trouvés au test de la V3.3 sur la Galaxy Tab S6 Lite (police système 1,3 en gras), sans rien changer au rendu du Galaxy S25. La V3.4 (versionName 3.4, versionCode 7) regroupe, dans cet ordre, les tickets Linear VAO-7, VAO-6, VAO-8, VAO-10 et VAO-9. Pour chaque ticket, l'analyse qui fait foi est le commentaire « [BA] Analyse » du ticket.

**Architecture :** une règle commune « Grandes polices » (R1 à R5), posée par VAO-7 dans la spec, s'applique à tous les textes touchés par la série. Chaque ticket a sa branche Linear, partie de `main`, et sa section ci-dessous.

**Technique :** Kotlin, Jetpack Compose, Material 3 déjà présents (BOM 2026.06.01). Aucune nouvelle dépendance. JUnit 4.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.4 ». **Modèles de données :** aucun modèle de données ne change pour VAO-7 (ni l'agent, ni son API, ni la base SQLite) ; `doc/superpowers/specs/statistiques-modele-de-donnees.md` reste valable tel quel. Les tickets suivants indiqueront s'ils en changent un.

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
| VAO-8 | | Voir l'analyse BA du ticket (à détailler au démarrage) | selon l'analyse |
| VAO-10 | | Voir l'analyse BA du ticket (à détailler au démarrage) | selon l'analyse |
| VAO-9 | | Voir l'analyse BA du ticket (à détailler au démarrage) | selon l'analyse |
| **Total** | | VAO-7 seul (les autres tickets s'ajoutent à leur démarrage) | **1 h 20** |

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

## VAO-8

À détailler au démarrage du ticket, d'après le commentaire « [BA] Analyse » de VAO-8. Applique la règle « Grandes polices » (R1 à R5) de la spec.

## VAO-10

À détailler au démarrage du ticket, d'après le commentaire « [BA] Analyse » de VAO-10.

## VAO-9

À détailler au démarrage du ticket, d'après le commentaire « [BA] Analyse » de VAO-9. Applique la règle « Grandes polices » (R1 à R5) de la spec.
