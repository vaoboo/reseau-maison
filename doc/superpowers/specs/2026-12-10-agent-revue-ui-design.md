# Agent de revue UI/UX et de suggestions : conception courte

Approuvée le 10 décembre 2026, réalisée le même jour après la v2 (`.claude/agents/revue-ui.md`).

## Intention

Disposer d'un relecteur produit et design, appelé à la demande, qui propose des évolutions de l'application Android `reseau-maison` (et de ce que l'agent Python peut lui fournir) en attendant la v2 et ses specs. Ses rapports doivent pouvoir nourrir les specs de la v2.

## Buts (décidés par la personne)

- Proposer de nouvelles fonctionnalités **en lecture seule** : consolidation de statistiques à partir de l'historique, comparaisons avec des données du web.
- Identifier les erreurs de conception de l'interface.
- Proposer des améliorations concrètes : nouvel écran, pop-up, panneau superposé, etc.
- Appuyer chaque suggestion sur des références de sites UI/UX reconnus, avec un lien.
- Exploiter les captures d'écran, et plus tard les maquettes et les specs de la v2.

## Non-buts et anti-buts

- L'agent ne modifie pas le code, ne lance pas de commande et ne commite pas.
- Aucune suggestion de commande ou d'action sur Home Assistant, la Freebox ou les appareils : la lecture seule reste la règle du projet. Une idée qui en demanderait une est classée « hors périmètre v1, à discuter ».
- Pas de suggestion qui expose l'API hors du LAN/VPN ou qui met un secret dans l'APK (« à éviter » de la spec).
- Pas de liste générique de bonnes pratiques sans lien avec un écran ou une donnée précise du projet.

## Approches étudiées

- **A. Sous-agent du projet** (`reseau-maison/.claude/agents/revue-ui.md`, versionné). Contexte séparé, outils limités à la lecture, à la recherche web et à l'écriture du rapport. Inconvénient : il ne voit pas les images collées dans la conversation ; elles doivent être déposées dans le dépôt. **Choix de la personne.**
- B. Compétence (skill) appliquée par la session principale : voit les images collées, mais garde tous les outils d'écriture et encombre la conversation.
- C. Sous-agent global dans le profil : réutilisable, mais non versionné avec le projet et sans ses règles.

## Conception (choix du constructeur, à corriger)

- **Fichier** : `reseau-maison/.claude/agents/revue-ui.md`, nom `revue-ui`, en français.
- **Outils** : `Read`, `Glob`, `Grep`, `WebSearch`, `WebFetch`, `Write`. Pas de `Edit` ni `Bash`. La consigne limite `Write` au seul fichier de rapport.
- **Modèle** : le plus capable disponible (`opus`), parce que le travail est surtout du jugement de design.
- **Entrées lues à chaque revue** :
  - les specs et plans dans `doc/superpowers/` (la spec la plus récente fait foi) ;
  - le code des écrans (`android/app/src/main/java/fr/maison/reseau/*Screen.kt`, `strings.xml`) ;
  - le contrat de l'API et les données disponibles (`agent/src/reseau_agent/api.py`, `store.py`) : seules ces données, ou celles que l'agent Python pourrait collecter en lecture seule, peuvent nourrir une nouvelle fonctionnalité ;
  - les maquettes de la v2 dans `doc/superpowers/maquettes/`, la spec de l'application v2 et les routes `/stats/*` (`stats.py`) ;
  - les captures dans `doc/captures/` (images PNG ou JPG, nommées par écran).
- **Interdits de lecture** : `config.toml`, `local.properties`, la base `reseau.db` et tout jeton.
- **Références web** : en priorité Material Design 3 (m3.material.io), les guides Android (developer.android.com/design), le Nielsen Norman Group (nngroup.com) et les WCAG pour l'accessibilité. Chaque suggestion cite au moins un lien réellement consulté pendant la revue, jamais un lien inventé.
- **Comparaisons web** : par exemple débits mesurés face aux débits annoncés de l'offre Freebox, ou disponibilité face à des repères publics. La source est toujours citée, et la donnée personnelle ne quitte jamais la maison : l'agent cherche des repères, il n'envoie rien.
- **Sortie** : un rapport `doc/revues/AAAA-MM-JJ-revue-ui.md` en français (`-2.md`, `-3.md` si un rapport existe déjà ce jour-là, jamais d'écrasement). Il contient :
  - un résumé de 5 lignes ;
  - les problèmes de conception constatés, par écran ;
  - les suggestions classées par priorité. Chacune donne le constat, la proposition, un croquis texte de l'écran ou de la pop-up si utile, la donnée utilisée (existante ou à collecter), l'effort estimé (S, M ou L) et la ou les références.
- **Appel** : « lance la revue UI » ou `@revue-ui`, avec éventuellement un sujet (« seulement l'écran des entités »).
- **Dossiers** : `doc/captures/` est créé avec un court README qui explique le nommage, par exemple `main-wifi.png` ou `entites-recherche.png`.

## Laissé au constructeur

- La formulation exacte des consignes de l'agent.
- Le gabarit précis du rapport, dans le respect des rubriques ci-dessus.
