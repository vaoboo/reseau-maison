# Agent : préchargement des appareils Home Assistant (VAO-12) : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans. Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** juste après un redémarrage de l'agent, le premier `/entities` renvoie déjà `devices_known: true` quand Home Assistant répond. Aujourd'hui, le premier rendu du modèle des appareils sur le Raspberry Pi prend environ 6 s, dépasse le délai de 5 s, et le cache attend 60 s avant de réessayer. Ticket Linear VAO-12 ; l'analyse qui fait foi est le commentaire « [BA] Analyse », option C retenue par l'utilisateur.

**Architecture :** `HomeAssistantClient.fetch_devices(timeout=…)` prend son délai en paramètre (5 s par défaut) et lève une `HaUnreachable` qui dit pourquoi elle a échoué (`kind` : délai dépassé, injoignable, réponse illisible, code HTTP). `DeviceCache` lit toujours les appareils dans une tâche de fond, avec un délai de 20 s (`DEVICES_BACKGROUND_TIMEOUT_SECONDS`) : `lookup` (appelé par `/entities`) démarre la lecture si elle est due, puis attend au plus 5 s (`LOOKUP_WAIT_SECONDS`) ; passé ce délai, il répond avec le dernier résultat (ou `devices_known: false`) et la lecture continue en fond. `preload()` lit dès le démarrage de l'agent et, en cas d'échec, refait un seul essai 60 s plus tard. `main.serve` lance `preload()` à côté de `collect_loop` et `purge_loop`, et l'annule à l'arrêt (avec la lecture en cours). Le modèle Jinja écrit chaque ligne directement au lieu de recopier la liste à chaque entité ; la réponse garde la même forme.

**Technique :** Python 3.12, asyncio, `httpx` déjà présent (aucune nouvelle dépendance). Tests pytest avec `httpx.MockTransport`, de fausses lectures et une horloge simulée : aucun appel réel à Home Assistant ni à l'agent en service.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, paragraphe « Appareil Home Assistant dans `/entities` (VAO-11, agent) » et tableau « Données lues par l'application ». **Modèles de données :** aucun changement (ni forme de `/entities`, ni `/status`, ni `/stats/*`, ni base SQLite).

## Contraintes globales

- Ni merge ni push sans demander. Branche Linear `vaoboo/vao-12-agent-la-premiere-lecture-des-appareils-home` (depuis `main`). Une tâche = un commit qui commence par « VAO-12 : ». Fichiers ajoutés un par un.
- Jamais `config.toml`, jeton, adresse de Home Assistant ou de l'agent, ni topic ntfy : ni dans le code, ni dans les journaux, ni dans un message.
- Cycle de collecte de 60 s inchangé : il ne lit jamais les appareils. `/entities` ne répond jamais 503 pour les appareils.
- Pas de redéploiement du service ReseauAgent dans ce plan : il est fait plus tard par l'agent support, avec l'accord de l'utilisateur. Le dossier est remis sur `main` à la fin (le service tourne sur le code du dossier).

## Durées estimées

| Tâche | Contenu | Durée estimée |
| --- | --- | --- |
| VAO-12-1 | Plan | 10 min |
| VAO-12-2 | Tests d'abord, puis délai en paramètre de `fetch_devices` et journal précis | 25 min |
| VAO-12-3 | Tests d'abord, puis `DeviceCache` : lecture en fond, attente bornée, préchargement | 45 min |
| VAO-12-4 | Tests d'abord, puis préchargement lancé et annulé par `main.serve` | 20 min |
| VAO-12-5 | Tests d'abord, puis modèle Jinja allégé | 15 min |
| VAO-12-6 | Spec | 15 min |
| (support) | Redéploiement et vérification `devices_known: true` 20 s après le redémarrage | 30 min |
| **Total** | | **2 h 40** |

## Tâches

### VAO-12-1 : plan

- [x] Ce plan, commit « VAO-12 : VAO-12-1 … ».

### VAO-12-2 : délai de `fetch_devices` et journal précis

- [ ] Tests (rouges d'abord) dans `agent/tests/test_devices.py` : le délai envoyé à httpx (extension `timeout` de la requête de `httpx.MockTransport`) vaut 5 s par défaut et la valeur demandée sinon ; un délai dépassé donne `kind == "timeout"`, une connexion refusée `"unreachable"`, une réponse illisible `"unreadable"`, un 401/403 `"http"` avec son code ; le journal du cache dit « délai dépassé (20 s) » et non « injoignable », garde « HTTP 403 » et « réponse illisible » ; jamais de jeton ni d'adresse.
- [ ] `collectors/home_assistant.py` : `HaUnreachable.kind`, `fetch_devices(timeout=DEVICES_TIMEOUT_SECONDS)`, `DEVICES_BACKGROUND_TIMEOUT_SECONDS = 20.0`. `devices.py` : message de journal selon `kind`.
- [ ] `pytest` vert, commit « VAO-12 : VAO-12-2 … ».

### VAO-12-3 : `DeviceCache` en tâche de fond

- [ ] Tests (rouges d'abord) : préchargement réussi, puis premier `lookup` avec `devices_known: true` sans nouvel appel ; lecture lente : `lookup` rend la main au bout de l'attente bornée (`devices_known: false`), sans lancer une deuxième lecture, puis le `lookup` suivant rend `devices_known: true` une fois la lecture finie ; attente bornée par défaut de 5 s ; préchargement en échec : `devices_known: false`, un seul nouvel essai au bout de 60 s (attente simulée), aucune exception ; préchargement réussi : pas de nouvel essai ; `aclose()` annule la lecture en cours. Les tests VAO-11 du cache restent verts (10 min, une minute entre deux lectures, dernier résultat gardé).
- [ ] `devices.py` : `_start`, `_read`, `refresh`, `preload`, `aclose`, `lookup` avec `asyncio.wait(…, timeout=LOOKUP_WAIT_SECONDS)` (la lecture n'est jamais annulée par l'attente).
- [ ] `pytest` vert, commit « VAO-12 : VAO-12-3 … ».

### VAO-12-4 : préchargement au démarrage

- [ ] Tests (rouges d'abord) dans `agent/tests/test_cycle.py` : `serve` lance `preload_devices(cache)` avec le cache passé à `create_app`, et l'annule à l'arrêt ; le cache lit avec le délai de fond (20 s) ; `run_cycle` ne fait toujours aucun appel `/api/template`.
- [ ] `main.py` : `preload_devices`, `DeviceCache(partial(ha.fetch_devices, timeout=DEVICES_BACKGROUND_TIMEOUT_SECONDS))`, tâche ajoutée à `tasks`, `devices.aclose()` à l'arrêt.
- [ ] `pytest` vert, commit « VAO-12 : VAO-12-4 … ».

### VAO-12-5 : modèle Jinja allégé

- [ ] Tests (rouges d'abord) : le modèle n'utilise plus `namespace` ni `ns.rows + [...]`, écrit chaque ligne par `to_json` entre `[` et `]`, avec une virgule sauf après la dernière ; `parse_devices` lit une réponse de cette forme comme avant ; `test_template_reads_device_id_and_both_names` reste vert.
- [ ] `DEVICES_TEMPLATE` réécrit (même réponse : liste JSON de `[entity_id, device_id, name_by_user, name]`).
- [ ] `pytest` vert, commit « VAO-12 : VAO-12-5 … ». Gain à mesurer par le support au redéploiement (pytest ne rend pas le modèle).

### VAO-12-6 : documentation

- [ ] Spec `app-v3-design.md` : paragraphe de lecture des appareils (préchargement, délai de fond 20 s, attente bornée 5 s, journal) et tableau des sources.
- [ ] Commit « VAO-12 : VAO-12-6 … ».
- [ ] À reporter par l'utilisateur (fichiers qui portent ses changements non commités) : `agent/README.md` (comportement du cache des appareils) et `doc/superpowers/specs/statistiques-modele-de-donnees.md` si elle décrit le cache (aucune forme de données ne change).
- [ ] Redéploiement par l'agent support, avec l'accord de l'utilisateur : sauvegarde de `reseau.db`, `nssm restart ReseauAgent`, attendre 20 s, `/entities` renvoie `devices_known: true` ; le journal ne montre pas « illisibles ».
