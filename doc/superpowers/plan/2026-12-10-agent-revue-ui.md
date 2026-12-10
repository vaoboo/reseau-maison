# Agent de revue UI/UX : plan de réalisation

> **Pour les agents :** sous-compétence requise : superpowers:subagent-driven-development (recommandé) ou superpowers:executing-plans. Étapes en cases `- [ ]`. Ne faire ni merge ni push sans demander. Ne jamais lire ni copier `config.toml` ni aucun jeton.

**Objectif :** livrer le sous-agent de projet `revue-ui`, appelé à la demande, qui produit un rapport de revue UI/UX et de suggestions pour l'application VaoHome v2.

**Architecture :** un fichier d'agent Claude Code versionné dans `.claude/agents/revue-ui.md` (consignes en français, outils de lecture, recherche web et écriture du seul rapport), un dossier `doc/captures/` pour les captures d'écran, un dossier `doc/revues/` pour les rapports, et un script de contrôle qui vérifie l'en-tête et les règles obligatoires de l'agent.

**Technologies :** Markdown avec en-tête YAML (format des sous-agents Claude Code), Python 3.12 de `agent/.venv` pour le script de contrôle (pytest).

**Spec :** `doc/superpowers/specs/2026-12-10-agent-revue-ui-design.md` (conception courte approuvée le 2026-12-10, approche A), complétée par la v2 livrée : `doc/superpowers/specs/2026-12-10-app-v2-design.md`, maquettes `doc/superpowers/maquettes/`, API `/stats/*` (`agent/src/reseau_agent/api.py`, `stats.py`).

## Contraintes globales

- Fichier `reseau-maison/.claude/agents/revue-ui.md`, nom `revue-ui`, en français, modèle `opus`.
- Outils : `Read`, `Glob`, `Grep`, `WebSearch`, `WebFetch`, `Write`. Pas de `Edit` ni `Bash`. `Write` limité au seul fichier de rapport `doc/revues/AAAA-MM-JJ-revue-ui.md`.
- Lecture seule du projet : aucune suggestion de commande sur Home Assistant, la Freebox ou les appareils (classée « hors périmètre, à discuter ») ; aucune exposition de l'API hors LAN/VPN ; aucun secret dans l'APK.
- L'agent ne lit jamais `config.toml`, `local.properties`, la base `reseau.db` ni aucun jeton ; il ne recopie aucune donnée personnelle dans une recherche web.
- Références : Material Design 3 (m3.material.io), developer.android.com/design, nngroup.com, WCAG ; chaque suggestion cite au moins un lien réellement consulté pendant la revue.
- Rapport : résumé de 5 lignes, problèmes par écran, suggestions par priorité (constat, proposition, croquis texte si utile, donnée utilisée existante ou à collecter, effort S/M/L, références).
- Seul `.claude/agents/` est versionné ; `.claude/settings.local.json` ne l'est jamais.

## Points de vigilance (Review Focus)

1. Aucune capture dans `doc/captures/` : l'agent travaille sur le code et les maquettes et le dit dans le résumé, sans échouer.
2. Sujet restreint (« seulement l'écran des entités ») : le rapport ne traite que ce sujet.
3. Rapport du jour déjà présent : l'agent écrit `AAAA-MM-JJ-revue-ui-2.md` au lieu d'écraser.
4. Page web inaccessible pendant la revue : la référence n'est pas citée (jamais de lien non consulté).
5. Idée qui demanderait d'agir sur un appareil : elle va dans « hors périmètre, à discuter », jamais dans les suggestions.

Les points 1 à 5 sont des consignes de l'agent vérifiées par le script de contrôle (tâche 1).

---

## Tâche 1 : fichier de l'agent, dossiers et contrôle

**Fichiers :**
- Créer : `.claude/agents/revue-ui.md`, `doc/captures/README.md`, `doc/revues/README.md`, `agent/tests/test_agent_revue_ui.py`
- Modifier : `.gitignore` (ignorer `.claude/*` sauf `.claude/agents/`)

- [ ] **Étape 1 : test qui échoue.** `agent/tests/test_agent_revue_ui.py` lit `../.claude/agents/revue-ui.md` (chemin relatif à la racine du dépôt) et vérifie :
  - `test_frontmatter` : l'en-tête YAML entre `---` contient `name: revue-ui`, `model: opus`, une `description` non vide, et `tools` vaut exactement l'ensemble `{Read, Glob, Grep, WebSearch, WebFetch, Write}` (ni `Edit` ni `Bash`).
  - `test_mandatory_rules` : le corps contient, chacun au moins une fois, les chaînes `doc/revues/`, `config.toml`, `hors périmètre`, `m3.material.io`, `nngroup.com`, `WCAG`, `doc/captures/`, `doc/superpowers/maquettes/`, `/stats`, `-2.md`.
  - `test_folders_documented` : `doc/captures/README.md` et `doc/revues/README.md` existent.
- [ ] **Étape 2 : lancer** `agent/.venv/Scripts/python -m pytest agent/tests/test_agent_revue_ui.py -q` → échec (fichier absent).
- [ ] **Étape 3 : écrire l'agent.** En-tête YAML (nom, description indiquant « à utiliser quand l'utilisateur demande une revue UI/UX ou des suggestions pour l'application », outils, modèle). Corps en français, dans cet ordre :
  1. Rôle : relecteur produit et design de VaoHome v2, lecture seule.
  2. Entrées à lire à chaque revue : specs et plans de `doc/superpowers/` (la plus récente fait foi), maquettes `doc/superpowers/maquettes/`, écrans Android (`android/app/src/main/java/fr/maison/reseau/*Screen.kt`, `ui/`, `charts/`, `res/values/strings.xml`), données disponibles (`agent/src/reseau_agent/api.py`, `stats.py`, `store.py`, routes `/status`, `/entities`, `/stats/*`), captures `doc/captures/`. Interdits de lecture : `config.toml`, `local.properties`, `reseau.db`, jetons.
  3. Règles : les cinq points de vigilance ci-dessus, la lecture seule, les données qui ne quittent pas la maison, les liens réellement consultés.
  4. Méthode : relire les écrans contre la spec et les maquettes, relever les écarts et erreurs de conception (hiérarchie, lisibilité, états vides/erreur, accessibilité, cohérence des libellés), chercher les références, proposer.
  5. Gabarit du rapport (rubriques des contraintes globales), nom du fichier et règle `-2.md`.
  6. Réponse finale : le chemin du rapport et le résumé de 5 lignes.
- [ ] **Étape 4 : dossiers.** `doc/captures/README.md` : nommage `<écran>-<variante>.png` (ex. `accueil-vpn.png`, `stats-30j.png`, `entites-filtre.png`, `detail-panne.png`), PNG ou JPG, aucune donnée sensible visible (jeton, URL publique). `doc/revues/README.md` : un rapport par revue, produit par `@revue-ui`, nommage `AAAA-MM-JJ-revue-ui.md`.
- [ ] **Étape 5 : `.gitignore`.** Ajouter `.claude/*` puis `!.claude/agents/` ; vérifier `git check-ignore .claude/settings.local.json` (ignoré) et `git check-ignore .claude/agents/revue-ui.md` (non ignoré).
- [ ] **Étape 6 : lancer** le test → PASS, puis `agent/.venv/Scripts/python -m pytest agent -q -W error` → tout passe.
- [ ] **Étape 7 : commit.** `git add .claude/agents doc/captures doc/revues agent/tests/test_agent_revue_ui.py .gitignore && git commit -m "feat: agent de revue UI/UX revue-ui"`

## Tâche 2 : documentation

**Fichiers :** modifier `doc/superpowers/specs/2026-12-10-agent-revue-ui-design.md`, `README.md` (racine, ou `android/README.md` s'il n'y a pas de README racine).

- [ ] **Étape 1 : spec.** Passer le statut de « Brouillon à approuver » à « Approuvée le 2026-12-10, réalisée » ; ajouter aux entrées les maquettes `doc/superpowers/maquettes/`, la spec app v2 et l'API `/stats/*` ; ajouter les interdits de lecture (`config.toml`, `local.properties`, `reseau.db`, jetons) et la règle `-2.md`.
- [ ] **Étape 2 : README.** Une section « Revue UI/UX » : déposer des captures dans `doc/captures/`, lancer « lance la revue UI » ou `@revue-ui` (avec un sujet éventuel), lire le rapport dans `doc/revues/`.
- [ ] **Étape 3 : commit.** `git add doc README.md android/README.md && git commit -m "docs: agent de revue UI/UX réalisé"`

## Essai (par l'utilisateur, hors plan)

Après la fusion, ouvrir une nouvelle session Claude Code dans `reseau-maison` (les sous-agents se chargent au démarrage), déposer une ou deux captures, puis demander « lance la revue UI, seulement l'écran des entités ». L'essai lance le modèle `opus` sur des pages web : il coûte des tokens, il reste donc à l'initiative de l'utilisateur.
