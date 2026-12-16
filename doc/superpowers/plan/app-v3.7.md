# Plan d'exécution — Version 3.7

> Tickets Linear, dans cet ordre de développement : **VAO-57 ⇐ VAO-60 ⇐ VAO-56 ⇐ VAO-55**
> (ordre demandé par l'utilisateur ; version posée par le commit de release final).
> Branche : `feat/v3.7` (worktree kind-falcon, base 948f8e4 = 3.6.3). Commits locaux préfixés
> par ticket, aucun merge ni push sans accord explicite.
>
> Note VAO-57/VAO-59 : VAO-57 est le doublon auto-déclaré de VAO-59 (« Fusionner Appareils
> et Scan en gardant le titre Appareils »), mais VAO-59 est dans la corbeille Linear
> (commentaire et lien Duplicate impossibles). Le périmètre VAO-59 est donc développé
> sous VAO-57, commits préfixés `VAO-57`.
>
> Correctif session précédente : les scopes inventés (nouveaux domaines suivis, compteur
> global en bannière, refonte de l'écran Réseau) ne correspondaient pas aux tickets réels ;
> ils sont abandonnés et leurs fichiers supprimés. Les scopes ci-dessous sont ceux des
> descriptions Linear lues le 15/12/2026.

## Règles communes

- Une tâche du plan = un commit préfixé par l'identifiant du ticket ; tests d'abord (TDD strict) pour la logique pure.
- Règles « Grandes polices » R1 ⇐ R5 de la V3.4 ; textes dans `strings.xml`, aucune couleur écrite dans un écran.
- Application en lecture seule, aucune nouvelle dépendance.
- Aucune adresse IP, aucun jeton, aucun nom d'appareil réel ni topic ntfy dans le code, les tickets, les commits ou les captures.
- À chaque évolution : spec (`specs/app-v3-design.md`), ce plan et modèles de données (`specs/statistiques-modele-de-donnees.md`) mis à jour ensemble.

## VAO-57 (périmètre VAO-59) — Fusionner Scan dans la section Appareils

État actuel : carte « Appareils » unique (4 rangées infra + « Appareils suivis »), puis carte
séparée « Scan » (`HomeNetworkCard`, titre « Scan » + une rangée).

1. Rangée Scan intégrée dans la carte Appareils : 4 rangées infra, rangée Scan (pastille/?? chevron,
   ouvre l'écran Réseau), rangée « Appareils suivis » en dernier.
2. Suppression du titre de section « Scan » et de la carte séparée (Compact et Expanded/tablette).
3. Logique pure nouvelle `homeCardRows` (`ui/HomeCardRows.kt`) : ordre des rangées de la carte,
   testée avant implémentation (`HomeCardRowsTest.kt`).
4. Critères VAO-59 : titre « Appareils » unique, 4 rangées infra maintenues, Scan intégré avec
   chevron, « Appareils suivis » en bas, aucun bloc séparé, comptage réseau inchangé
   (`networkSummary`), bannière inchangée, tablette paysage OK, tests verts.

## VAO-60 — Renommer l'application en VaoHome_IA

1. `app_name` : « Réseau maison » ⇐ « VaoHome_IA » (nom sous l'icône / lanceur).
2. `home_title` : « VaoHome » ⇐ « VaoHome_IA » (titre de l'Accueil) ; `main_title` aligné si utilisé.
3. `applicationId` inchangé (`fr.maison.reseau`) : le changer créerait une nouvelle application
   et perdrait les réglages saisis. Le ticket le dit « éventuellement » ; décision documentée ici.
4. Test : nouveau test lisant `strings.xml` (`AppNameStringsTest`) + suite complète verte + build.
5. Spec mise à jour (nom affiché V3.7).

## VAO-56 — Statistiques de l'agent sur le PC dans Statistiques

Suivi des « Travaux requis » du ticket (la « carte Vitesse descendante » n'a aucune donnée
source pour l'agent — aucun échantillon de vitesse ne concerne l'agent — et n'est donc pas
créée ; écart signalé en commentaire du ticket) :

1. Agent Python : `'agent'` ajouté à `STATS_COMPONENTS` (`stats.py`) ⇐ `/stats/components`
   renvoie la 4e rangée infra (disponibilité, bande de jours, note de coupures).
   Sémantique inchangée : disponibilité sur le temps observé (l'agent n'a jamais de coupure
   enregistrée, `test_agent_component_never_gets_an_outage` le garantit).
2. Android : aucun changement structurel — `groupStatsComponents` place déjà `agent` dans
   les infrastructures (test existant `StatsGroupingTest`). Vérifié par la suite complète.
3. Test Python nouveau (`test_stats_agent.py`) AVANT le changement ; l'assertion existante
   de `test_api_stats.py` (liste exacte freebox/ha/tapo) est mise à jour dans le même commit :
   le comportement change par le ticket lui-même (exception documentée à l'immuabilité TDD).
4. Critères : rangée « Agent sur le PC » dans « Disponibilité, jour par jour » (7/30/60 jours),
   bande + note de coupures, aucune donnée ⇐ « — »/sans mesure sans planter, thèmes clair/sombre.

## VAO-55 — Affichage de l'état agent sur l'Accueil (rangée Scan)

État actuel (3.6.3) : migration v5 + table `agent_status` + `record_agent_status` existent,
mais (a) `record_agent_status` passe 5 paramètres pour 4 `?` et ne met jamais à jour
`last_success` (COALESCE sur l'ancienne valeur), (b) la table n'est relue nulle part,
(c) les strings `agent_status_*` ne sont affichées nulle part.

1. Python `store.py` : `record_agent_status` corrigée (`last_success` mis à jour si et
   seulement si `status == 'ok'`, nombre de paramètres exact) + `get_agent_status()`.
2. Python `api.py` : `/status` expose sur le composant `agent` les champs optionnels
   `agent_status` (ok/error/offline), `agent_last_success` et `agent_last_seen`
   (epoch s, absents si l'agent est plus ancien ou sans table — l'app reste compatible).
   `create_app(..., get_agent_status=...)`, câblé dans `main.py` ; l'enregistrement dans
   `run_cycle` passe dans le try de stockage (une panne de stockage ne bloque jamais le cycle).
3. Android : `ComponentStatus` gagne les 3 champs optionnels (défaut null) ;
   fonction pure nouvelle `agentStatusText` (`ui/AgentStatusModel.kt`, `UiStrings` étendu :
   `agentStatusOffline`, formats `%s` avec `formatDuration`) testée avant implémentation
   (`AgentStatusModelTest.kt`).
4. Affichage : la rangée Scan (VAO-57) ajoute l'état agent au sous-titre :
   synthèse réseau + « · Agent : en ligne · Dernier succès il y a 5 min » (2 lignes max, R1/R2).
   Sans données (ancien agent) : comportement actuel inchangé.
5. Tests Python nouveaux AVANT correction (`test_agent_status.py` : record ok/error/offline,
   last_success conservé, lecture API /status).
6. Spec + modèles de données : schéma v5 `agent_status` (déjà migré), champs `/status` V3.7.

## Release 3.7

- Commit final préfixé `VAO-55/56/57/60` : `versionName "3.7"`, `versionCode 12`.
- `./gradlew testDebugUnitTest assembleDebug` verts ; `pytest` agent vert.
- Déploiement S25 + tablette (skill `tests-appareils`), captures clair/sombre, revue UX/UI.
- Merge/push : après accord explicite uniquement.

## Critères d'acceptation de la série

- [ ] Accueil : une seule section « Appareils » (infra ×4, Scan, Appareils suivis), titre unique.
- [ ] Rangée Scan : état agent affiché quand l'agent le fournit ; repli propre sinon.
- [ ] Statistiques : rangée « Agent sur le PC » présente sur 7/30/60 jours.
- [ ] Nom affiché « VaoHome_IA » (lanceur + Accueil), `applicationId` inchangé, données conservées.
- [ ] Tests unitaires Python et Android verts ; build debug vert.
- [ ] Aucune adresse/jeton/nom réel dans le code, les commits ou les captures.
