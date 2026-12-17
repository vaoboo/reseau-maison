# Réseau Maison (CAIA)

Supervision d'une maison connectée : un agent Python tourne 24 h/24 sur un PC Windows et surveille Home Assistant, la Freebox, les appareils Tapo et l'inventaire réseau ; une application Android affiche l'état, les statistiques et les entités, à travers le VPN de la Freebox.

## Le projet

- **`agent/`** : l'agent Python (FastAPI + SQLite) qui interroge Home Assistant (Raspberry Pi), la Freebox et le mesh TP-Link Deco, enregistre la disponibilité et les coupures, et expose `/status`, `/entities`, `/stats/*`, `/network`, `/followed`.
- **`android/`** : l'application Android (Kotlin, Jetpack Compose) qui lit l'agent : Accueil, Statistiques, Entités, Détail, Suivis, Réseau, Réglages.
- **`doc/superpowers/`** : la conception - spec (`specs/`), plans (`plan/`), maquettes (`maquettes/`), modèles de données.
- **`doc/equipe/`** : les règles de l'équipe d'agents (flux Linear).
- **`AGENTS.md` / `CLAUDE.md`** : les instructions permanentes des agents qui travaillent sur ce dépôt.

Qualité : TDD strict (hook `tdd_guard.py`), aucune nouvelle dépendance sans ticket validé, aucune IP / jeton / nom d'appareil réel dans le code ou les commits.

## L'équipe d'agents

![L'équipe CAIA](doc/equipe/team.png)

*Les agents de CAIA en open space ; **Vaobo**, directeur, à part dans son bureau vitré (à droite).*

Le travail est piloté depuis le projet Linear « Réseau Maison » (équipe VAO). Chaque action laisse un commentaire signé dans le ticket.

| Agent | Rôle | Signature |
| --- | --- | --- |
| **Hugo** | Leader : orchestre, distribue le backlog, clôture | `[Leader]` |
| **Benoua** | Business analyst : analyse, critères d'acceptation | `[BA]` |
| **Dave** | Développeur Android / Python | `[Dev]` |
| **Ariane** | Experte UX / design (alias ARC_UI), maquettes | Ariane |
| **Léa** | Revue UX/UI : captures vs maquette | `[Léa]` |
| **Théo** | Testeur : tests unitaires, compilation, parcours appareil | `[Théo]` |
| **Sam** | Support PC : agent Python, service Windows `ReseauAgent` | `[Sam]` |
| **Pierre** | Lead technique : revue des PR, qualité / TDD, merge autonome | `[Pierre]` |
| **Claire** | Agent KPI : temps, tokens, vélocité | `[Claire]` |
| **Vaobo** | Directeur : décisions produit et validation (humain) | - |

## Versions

L'application Android suit `versionName` / `versionCode` de `android/app/build.gradle.kts`. Chaque version est détaillée dans `doc/superpowers/specs/app-v3-design.md`.

Le `versionName` n'est incrémenté qu'au moment d'une release : plusieurs tickets peuvent être validés dans `main` avant le bump. Le tableau dit ce qui est déjà validé dans `main`.

| Version | Code | Apport principal | Validée dans main |
| --- | --- | --- | --- |
| V3.1 | 4 | Corrections des écarts du test complet du 11/12/2026 | ✅ |
| V3.2 | 5 | 14 suggestions de la revue UI/UX du 11/12/2026 | ✅ |
| V3.3 | 6 | Tablette (mise en page adaptative, paysage) | ✅ |
| V3.4 | 7 | Grandes polices (règles R1 à R5), appareil des entités | ✅ |
| V3.5 | 8 | Revue UI/UX du 11/12 (2e passe) | ✅ |
| V3.6 | 11 | Appareils suivis et inventaire réseau (Meross, HA, Freebox / Deco) | ✅ |
| V3.7 | 12 | État de l'agent, statistiques de l'agent, rangée Réseau | ✅ |
| V3.8 | 13 | Rangée « Réseau », app renommée CAIA, période unique 7/30/60 | ✅ |
| V3.8.1 | 14 | Correctifs (appareils hors ligne, rangée Agent) - **version installée** | ✅ |
| V3.9 (à venir) | non incrémentée | Suivis par entité, sélection par appareil (VAO-76) | ✅ contenu dans main |

Depuis la 3.8.1, déjà validé dans `main` sans incrément de version : VAO-76 (suivis par entité, sélection par appareil), VAO-78 (compteurs de la ligne Suivis), VAO-79 (recherche dans Suivis), VAO-81 (badge d'état retiré), VAO-83 (nettoyage des branches par Pierre), VAO-84 (photo d'équipe du README).

## Tests

```powershell
# Agent (depuis agent/, venv agent/.venv)
python -m pytest agent/tests/ -q

# Application Android (depuis android/)
.\gradlew.bat :app:testDebugUnitTest
```

Les parcours UI sur appareil se font sur la tablette Galaxy Tab A9 (SM-X110), en paysage.
