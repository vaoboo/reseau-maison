# Plan d'exécution - VAO-72 « Renommer l'application en CAIA »

> Source : VAO-72 (Linear, Urgent, Improvement). Analyse Benoua du 16/12/2026, réponses de l'utilisateur : test `AppNameStringsTest.kt` modifiable exceptionnellement, pas d'ajout dans « À propos ».
> Branche : `vaoboo/vao-72-renommer-l-application-en-caia`, depuis `origin/feat/v3.7` (3.8.1 fusionnée).

## 1. Décisions déjà prises (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Nom visible | « CAIA » (remplace « VaoHome_IA ») |
| Renommés | `app_name` (lanceur), `home_title` (Accueil), `main_title` (chaîne non utilisée), aperçu `TopBarPreview` |
| Test | `AppNameStringsTest.kt` mis à jour avec « CAIA » - exception TDD validée par l'utilisateur (16/12/2026) |
| « À propos » | Inchangé (n'affiche que la version) |
| Inchangés | `applicationId`/namespace `fr.maison.reseau`, noms techniques (`VaoHomeTheme`, `ReseauAgent`…), dépôt GitHub, équipe/projet Linear, prénoms d'agents, icône, documents historiques |
| Version | Aucun bump dans ce ticket (il sera décidé dans le ticket de version) |

## 2. Task 1 : renommage visible et mise à jour du test

**Fichiers :** `android/app/src/main/res/values/strings.xml`, `android/app/src/main/java/fr/maison/reseau/ui/Components.kt`, `android/app/src/test/java/fr/maison/reseau/AppNameStringsTest.kt`, ce plan.

- [x] Étape 1 : mettre à jour `AppNameStringsTest.kt` (docstring et assertions `app_name`/`home_title` en « CAIA »).
- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest` depuis `android\` → ÉCHEC attendu (les valeurs sont encore VaoHome_IA).
- [x] Étape 3 : remplacer « VaoHome_IA » par « CAIA » dans `strings.xml` (`app_name`, `main_title`, `home_title`) et dans l'aperçu `Components.kt` (`TopBarPreview`).
- [x] Étape 4 : relancer `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS.
- [x] Étape 5 : commit `VAO-72 : renomme l'application en CAIA (lanceur et Accueil)`.

## 3. Task 2 : documentation vivante

**Fichiers :** `android/README.md`, `AGENTS.md`, `.claude/skills/tests-appareils/SKILL.md`, `doc/superpowers/specs/app-v3-design.md` (note de version), ce plan (cases cochées).

- [x] Étape 1 : `rg "VaoHome_IA"` sur le dépôt et remplacer partout où c'est une référence vivante (README Android, AGENTS.md, skill de test, spec). Laisser l'historique (plans/specs des versions passées, tickets Linear) intact.
- [x] Étape 2 : ajouter une ligne dans la spec (section de la dernière version) : « CAIA remplace VaoHome_IA comme nom affiché (VAO-72) ; identifiant de package inchangé ».
- [x] Étape 3 : `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS.
- [x] Étape 4 : commit `VAO-72 : documente le renommage CAIA`.

## 4. Risques

- Le test suivi `AppNameStringsTest.kt` est modifié : exception validée explicitement par l'utilisateur, à rappeler dans le commentaire `[Dev]`.
- Ne pas toucher `applicationId`/namespace : les réglages saisis sur les appareils seraient perdus.
- Aucun modèle de données ne change.
