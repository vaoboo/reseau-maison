# Application Android V3.8 : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** ouvrir la version 3.8 avec VAO-71 (urgent) : sur la page d'accueil, la rangée d'inventaire réseau passe de « Scan » à « Réseau ». Ticket Linear VAO-71 ; l'analyse BA du ticket fait foi.

**Base de référence :** la version installée sur le Galaxy S25 (3.7, versionCode 12, branche `feat/v3.7` après le merge de VAO-20, PR #27). Branche de travail : `vaoboo/vao-71-accueil-renommer-scan-en-reseau-version-38`, depuis `origin/feat/v3.7` (4dbf2fc).

**Architecture :** une seule chaîne de ressource change (`home_network` dans `res/values/strings.xml`) ; le code, l'ordre des rangées, le sous-titre et la destination ne changent pas. Les noms internes (`HomeCardRow.Scan`, commentaires, tests existants) sont inchangés — les renommer imposerait de modifier des tests déjà suivis (interdit par le protocole TDD strict). L'écran de destination est déjà titré « Réseau » (`network_title`), inchangé.

**Technique :** Kotlin, Jetpack Compose, Material 3 déjà présents, JUnit 4. Aucune nouvelle dépendance, lecture seule. Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application).

**Spec :** `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.8 ».

## Contraintes globales

- PR toujours proposée ; Pierre (tech lead) la revoit et la fusionne s'il l'approuve, sans accord préalable de l'utilisateur (décision du 16/12/2026, inscrite dans `CLAUDE.md` et `doc/equipe/regles-linear.md`).
- Jamais `config.toml`, jeton, adresse privée de l'agent ni topic ntfy ; jamais `ui-captures/` ni `ui_preview.png` dans un commit.
- Une tâche = un commit préfixé « VAO-71 : ». Depuis `android\` : `.\gradlew.bat testDebugUnitTest assembleDebug` vert avant chaque commit.
- VAO-69 (In Progress, écran Réseau) se rebasera après VAO-71 : ne pas développer en parallèle sur cette base.

## Tâches

### VAO-71-1 : plan et spec V3.8
**Durée estimée :** 15 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md`.
- [x] Section « Changements de la V3.8 » dans la spec (VAO-71 : libellé « Réseau », historique VAO-54/VAO-57 conservé, aucun modèle ne change).
- [x] Ce plan (tâches VAO-71-1 à VAO-71-4, base de référence S25).

### VAO-71-2 : renommage et version 3.8
**Durée estimée :** 20 min
**Fichiers :** `res/values/strings.xml`, `android/app/build.gradle.kts`.
- [x] `home_network` : « Scan » → « Réseau » (seul libellé visible modifié).
- [x] `versionName` « 3.8 », `versionCode` 13.
- [x] Tests et build verts ; commit.

### VAO-71-3 : vérification sur appareils (testeur)
**Durée estimée :** 30 min
- [ ] Tablette d'abord (cible Expanded) puis Galaxy S25 : accueil clair/sombre, rangée « Réseau », sous-titre inchangé, destination « Réseau » ; captures `ui-captures/` (non commitées), `logcat AndroidRuntime:E` vide. Compte rendu dans `verification-v3.md`.

### VAO-71-4 : PR, revue Pierre et merge
**Durée estimée :** 15 min
- [ ] PR vers `feat/v3.7` ; revue Pierre ; si approuvée, merge par Pierre (règle du 16/12/2026), tracé en commentaire `[Pierre]` dans VAO-71.
