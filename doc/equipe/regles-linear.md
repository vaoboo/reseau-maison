# Règles de l'équipe d'agents (projet Linear « Réseau Maison », équipe VAO)

Projet : https://linear.app/vaohome/project/reseau-maison-bea17903c08e/issues
Équipe Linear : VaoHome (clé VAO). Dépôt : vaoboo/reseau-maison. Langue de tous les tickets et commentaires : français.

## L'équipe (prénoms des agents)

| Prénom | Rôle | Signature Linear |
| --- | --- | --- |
| Hugo | Leader (`/equipe`) : orchestre, clôture | `[Leader]` (inchangée) |
| Benoua | Business analyst : analyse Backlog, critères d'acceptation | `[BA]` |
| Dave | Développeur Android/Python | `[Dev]` |
| Ariane | Expert UX/design (alias ARC_UI), rapports dans `doc/revues/` | rapport signé Ariane |
| Léa | Revue UX/UI et vérifications sur tablette : captures vs maquette, parcours UI, tickets d'écarts | `[Léa]` |
| Théo | Testeur : tests unitaires, compilation, parcours appareils | `[Théo]` |
| Sam | Support PC : agent Python, service Windows `ReseauAgent` | `[Sam]` |
| Pierre | Lead technique : revue PR, qualité/TDD, merge autonome | `[Pierre]` |
| Claire | Agent KPI : temps/tickets, tokens, vélocité (après Pierre) | `[Claire]` |

## Colonnes (statuts) existantes, avec leur sens
| Statut | Sens |
| --- | --- |
| Backlog | Idée dictée ou proposée, à analyser. Benoua le passe en Todo quand son analyse est faite sans question ouverte. |
| Todo | Analysé, sans question ouverte : le ticket peut être développé (plus d'autorisation manuelle de l'utilisateur). |
| In Progress | Développement et tests locaux en cours. |
| In Review | Développé, compilé et testé en unitaire : déployé aussitôt sur les appareils, puis test sur téléphone et revue UX/UI. |
| Done | Déployé, testé sur le téléphone, revue faite. |
| Canceled / Duplicate | Abandonné ou doublon, avec un commentaire qui explique pourquoi. |

## Étiquettes (créées par le leader au premier lancement si elles manquent)
| Étiquette | Posée par | Sens |
| --- | --- | --- |
| question | Benoua | Benoua attend une réponse de l'utilisateur dans un commentaire. |
| à-valider | Benoua | Ancienne étiquette (analyse terminée en attente d'accord). N'est plus posée : le ticket analysé passe directement en Todo. |
| go-déploiement | — | Ancienne autorisation 2. N'est plus nécessaire : un ticket In Review testé est déployé sans l'attendre. |
| revue-ux | Léa (revue UX/UI) | Ticket créé à partir d'une proposition de la revue. |
| support | Sam (support) | Ticket créé à partir d'une panne du PC ou de l'agent Python, ou d'un problème remonté. |
Étiquettes déjà présentes à réutiliser : Feature, Bug, Improvement. Chaque ticket a un type (Feature, Bug ou Improvement).

## Flux
1. L'utilisateur dicte un ticket (Backlog).
2. Benoua : analyse en commentaire (objectif, critères d'acceptation, écrans et fichiers touchés, risques). Questions : étiquette `question` (le ticket reste en Backlog) ; sinon Benoua passe le ticket en Todo.
3. Plus d'autorisation manuelle : le ticket analysé est en Todo, le leader lance Dave.
4. Dave : passe le ticket en In Progress, travaille sur la branche indiquée par Linear (champ gitBranchName), tests d'abord pour la logique pure, commits locaux, aucun push.
5. Théo (testeur) : tests unitaires et compilation. Si tout est vert : In Review, commentaire « prêt à déployer ».
6. Plus d'autorisation manuelle : Hugo fait déployer aussitôt le ticket In Review testé.
7. Dave déploie sur le Galaxy S25 (adb). Théo : parcours UI sur téléphone avec captures. Léa (revue UX/UI) : analyse des captures, une proposition = un nouveau ticket (Backlog, étiquette `revue-ux`).
7bis. Sam (support) : si un test détecte que l'agent Python ne répond pas ou que le service Windows ReseauAgent est arrêté, Hugo lance Sam (diagnostic, relance, vérification) puis relance Théo. Sam trace tout dans le ticket.
8. La PR est approuvée (revue Pierre incluse) puis fusionnée : Done, commentaire de clôture. Tant que la PR n'est pas approuvée, le ticket reste In Review. Sinon : nouveau ticket Bug (Backlog) lié au premier, et le ticket initial revient en In Progress.
9. Merge : Pierre (tech lead) revoit chaque PR. S'il l'approuve, il la fusionne lui-même, sans accord préalable de l'utilisateur (décision de l'utilisateur du 16/12/2026), et trace le merge par un commentaire `[Pierre]`. Hors PR revue et approuvée par Pierre, aucun merge ni push sans accord explicite.

## Vérifications tablette et rôle du leader (adopté le 17/12/2026, décisions de l'utilisateur)

- **Vérifications sur tablette : Léa.** Les parcours UI, la comparaison des captures avec la maquette et la revue se font sur la tablette Galaxy Tab A9, en paysage. Un écart constaté donne un ticket (Backlog, étiquette `revue-ux`).
- **Leader orchestrateur seulement.** Hugo (`/equipe`) n'exécute aucune tâche lui-même : il lance les agents et clôture. Si une tâche n'est couverte par aucun agent, il la signale à l'utilisateur au lieu de la faire.

## Anti-régression de version (adopté le 16/12/2026, proposition Hugo)

Constat qui a motivé ces règles : la 3.8, construite depuis une branche de version qui ne contenait pas des correctifs déjà livrés ailleurs (VAO-69, VAO-63), les a fait disparaître sur les appareils.

- **Une seule ligne d'intégration : une release part de `main`.** Avant chaque bump de version, `git merge origin/main` dans la branche de version (ou branche éphémère depuis `main`), puis contrôle : `git log HEAD..origin/main` doit être vide.
- **Checklist de version dans le ticket de version** : croiser `git log <tag précédent>..origin/main` avec les tickets Done de Linear, chaque `VAO-xx` coché « présent dans la branche ». Un tag `vX.Y.Z` par release, sur le commit de release dans `main`, rend la liste automatique.
- **Parcours de fumée après déploiement** : rejouer sur l'appareil les correctifs phares de la version et contrôler le `versionName` installé (`adb shell dumpsys package fr.maison.reseau`).
- **Done = PR fusionnée** dans sa branche d'intégration (à terme `main`).
- Écarté après analyse : tests UI instrumentés automatisés, branche `develop`, hash de commit embarqué dans l'app (coût supérieur au bénéfice).

## Traçabilité
- Chaque action d'agent laisse un commentaire signé : « [BA] » (Benoua), « [Dev] » (Dave), « [Théo] » (testeur), « [Léa] » (revue UX/UI), « [Sam] » (support), « [Claire] » (agent KPI), « [Pierre] » (lead technique), « [Leader] » (Hugo), avec ce qui a été fait et le résultat.
- Chaque commit mentionne l'identifiant du ticket (par exemple « VAO-12 : ajoute … »). Le nom de branche est celui fourni par Linear.
- Chaque commit de développement annote les **tokens réels** consommés pour la tâche au format `tok:N` (obligatoire pour tout développeur/agent qui committe) : Claire (agent KPI) en déduit la médiane tokens/ticket et la vélocité. Ne jamais inventer un nombre sans rapport avec la session réelle.
- Un agent qui crée un ticket y met : contexte, critère d'acceptation, type, priorité proposée, lien vers le ticket d'origine.
- Vérifier d'abord avec list_issues qu'un ticket équivalent n'existe pas.

## Priorités
Linear : 1 Urgent, 2 High, 3 Medium, 4 Low, 0 sans priorité (traité en dernier). À priorité égale, le plus ancien d'abord.

## Sécurité
Le fichier d'avancement de Dave (`%TEMP%\reseau-maison-avancement.txt`) reste le suivi à la minute ; Linear reçoit seulement les jalons.
Ne jamais écrire, copier ou afficher config.toml, un jeton, l'adresse privée de l'agent ou le topic ntfy, ni dans le code, ni dans un ticket, ni dans un commentaire, ni dans une capture jointe. Aucun `pm clear`. Aucune nouvelle dépendance sans ticket validé qui la mentionne.
