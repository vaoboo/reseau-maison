# Réseau maison (VaoHome) : projet, règles et tests UI sur Galaxy S25 et Galaxy Tab S6 Lite

## Le projet
- Agent Python (PC Windows, 24h/24) qui surveille Home Assistant (Raspberry Pi dédié), la Freebox et les appareils Tapo, avec une base SQLite et une API `/status`, `/entities`, `/stats/*`.
- Application Android personnelle, lecture seule (sauf la sélection de suivi, VAO-76), qui lit l'agent à travers le VPN OpenVPN de la Freebox.
- Références (elles font foi, dans cet ordre) : la maquette `doc/superpowers/maquettes/`, la spec `doc/superpowers/specs/app-v3-design.md`, les plans `doc/superpowers/plan/app-v3.md`, `doc/superpowers/plan/app-v3.1.md`, `doc/superpowers/plan/app-v3.2.md` et `doc/superpowers/plan/app-v3.3.md`, les modèles de données dans `doc/superpowers/specs/`.

## Équipe d'agents
Le travail est piloté depuis le projet Linear « Réseau Maison » (équipe VAO). Règles dans `doc/equipe/regles-linear.md`. Le leader est la commande `/equipe`. Chaque action est tracée par un commentaire signé dans le ticket et chaque commit commence par l'identifiant du ticket. Plus d'autorisation manuelle : un ticket analysé par Benoua sans question ouverte passe directement en Todo et est développé, et un ticket In Review testé (tests unitaires et compilation verts) est déployé sur les appareils sans attendre d'étiquette `go-déploiement`. Les PR sont toujours proposées ; Pierre (tech lead) les revoit et, s'il les approuve, les fusionne lui-même sans accord préalable de l'utilisateur (décision de l'utilisateur du 16/12/2026). Hors ce cas, aucun merge ni push sans accord explicite.

## Règles absolues
- Ne fais ni merge ni push sans me demander, sauf la fusion par Pierre (tech lead) des PR qu'il a approuvées : pas besoin de mon accord pour ce merge (décision du 16/12/2026).
- Ne copie, ne lis à voix haute et n'écris jamais `config.toml`, un jeton, l'adresse privée de l'agent ni le topic ntfy : ni dans le code, ni dans l'APK, ni dans un commit, ni dans un message. Si l'application a besoin d'être configurée, demande-moi de la configurer moi-même sur le téléphone (écran Réglages).
- Aucune nouvelle dépendance (pas de bibliothèque de navigation, de graphiques ni `material-icons-extended`).
- L'application est en lecture seule, sauf la sélection de suivi (VAO-76) : elle peut écrire la liste des entités suivies de CET appareil via `PUT /followed` (en-tête `X-Device-Id`). Aucune autre commande n'est envoyée à l'agent.
- À chaque évolution de l'application, mets à jour ensemble la spec, le plan et les modèles de données dans `doc/superpowers/`.
- Ne commite jamais le dossier `ui-captures/` ni `ui_preview.png` (ils peuvent montrer des adresses ou des données de ma maison). Vérifie que `.gitignore` contient `ui-captures/` et `ui_preview.png`.
- Une tâche du plan = un commit. Logique pure : test d'abord.
- Chaque commit de développement annote les tokens réels consommés pour la tâche (`tok:N` dans le message, obligatoire pour tout développeur/agent qui committe) pour que Claire (agent KPI) mesure tokens/ticket et vélocité. Ne jamais inventer un nombre sans rapport avec la session réelle.

## Environnement de build et de test
- Windows, PowerShell, depuis la racine du projet Android (là où se trouve `gradlew.bat`).
- Projet Android dans `android/` ; les commandes Gradle se lancent depuis `android\`.
- Cible : Samsung Galaxy S25 (6,2", 1080 × 2340 px, One UI), connecté en ADB sans fil. Si `adb devices` ne montre pas l'appareil en état `device`, arrête-toi et demande-moi de relancer `adb connect`.
- Deuxième cible (V3.3) : Samsung Galaxy Tab S6 Lite (10,4", 2000 × 1200 px, environ 1 333 × 800 dp en paysage, One UI), **en paysage seulement**, en débogage sans fil (`adb connect` fait par moi au moment des tests). Avant le premier test, lis `adb -s $S shell wm size` et `adb -s $S shell wm density` : la largeur en paysage doit rester d'au moins 840 dp (zoom d'affichage One UI). Si la tablette n'est pas en état `device`, arrête-toi et demande-moi de relancer `adb connect`.
- Deux appareils connectés ensemble : **chaque commande adb prend `-s <série>`** (série lue dans `adb devices`), sinon adb répond « more than one device ». Dans les blocs du skill `tests-appareils`, `$S` contient la série de l'appareil testé (`$S = "<série>"` au début de chaque commande).
- Package : `fr.maison.reseau`. Activité de lancement via `monkey`.

## Tests sur les appareils
Avant de tester, déployer ou vérifier l'interface sur le téléphone ou la tablette, lis `.claude/skills/tests-appareils/SKILL.md` (outil Skill `tests-appareils`, ou lecture du fichier) : déploiement, outils adb, parcours complet, critères UI et compte rendu.

Règles valables même sans avoir lu ce fichier :
- Pour les prochains développements, priorise les tests sur la tablette associée (Galaxy Tab S6 Lite, paysage, classe Expanded) : c'est la cible de référence pour détecter les écarts de mise en page (note utilisateur du 15/12/2026, pendant la V3.7). Le Galaxy S25 reste aussi vérifié, mais la tablette passe en premier quand les deux appareils sont disponibles.
- Ne fais jamais `adb shell pm clear fr.maison.reseau` sans me le demander : il efface l'adresse de l'agent et le jeton que j'ai saisis.
- Sur l'écran Réglages, n'affiche pas les textes de l'écran (`Dump`) : ils contiennent l'adresse de l'agent. Si le téléphone est verrouillé, arrête-toi et demande-moi de le déverrouiller.
- Ne corrige les écarts dans les fichiers `@Composable` que si je te le demande, puis relance le cycle pour vérifier.

## Protocole TDD Strict (Verrouillé par Hooks)

Ce dépôt applique un cycle **Test-Driven Development (TDD)** strict contrôlé techniquement par des hooks (`.claude/hooks/tdd_guard.py`). Tout contournement est bloqué automatiquement.

### 1. Règles fondamentales
1. **Nouveau test obligatoire avant le code** : Pour toute nouvelle fonctionnalité ou correction de bug, tu dois d'abord créer un **nouveau fichier de test** (Kotlin dans `src/test/.../*Test.kt` ou `*Spec.kt`, Python dans `tests/**/test_*.py` ou `*_test.py`) avant toute modification du code applicatif.
2. **Preuve d'échec (Phase RED)** : Après avoir écrit le test, exécute-le immédiatement (`./gradlew test` ou `pytest`). Le test **doit échouer au moins une fois** (échec d'assertion ou de compilation dû à la classe/fonction manquante) pour déverrouiller l'accès au code applicatif. Si le test passe du premier coup, revois tes assertions : un test qui ne peut pas échouer est invalide.
3. **Immutabilité des tests** :
   - Il est **strictement interdit** de modifier un fichier de test déjà suivi par Git.
   - Une fois l'échec initial confirmé (Phase GREEN), il est **strictement interdit** de modifier le nouveau fichier de test pour le faire passer. Seul le code applicatif doit être ajusté.

### 2. Conduite à tenir en cas de blocage `[BLOCAGE TDD STRICT]`
- **Si l'écriture dans `src/main` ou un module Python est bloquée** : Ne tente pas de contourner le blocage (pas de redirection bash, pas d'écriture via script). Crée d'abord le fichier de test manquant et lance le test runner pour enregistrer l'échec.
- **Si l'édition d'un test existant est bloquée** : Arrête immédiatement ton action. Explique-moi quel test échoue, pourquoi la spécification semble avoir changé, et **attends ma validation explicite** avant de poursuivre.
- **Si un nouveau test passe immédiatement sans échouer** : Le code applicatif restera verrouillé. Vérifie que ton test appelle bien le nouveau comportement attendu et que l'assertion échoue réellement avant l'implémentation.
