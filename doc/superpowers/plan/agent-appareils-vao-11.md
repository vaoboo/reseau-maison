# Agent : appareil Home Assistant dans /entities (VAO-11) : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans. Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** `/entities` donne, pour chaque entité, l'appareil Home Assistant auquel elle appartient (`device_id`, `device_name`) et dit si l'agent a pu lire les appareils (`devices_known`). L'application (VAO-6) s'en sert pour regrouper la liste par appareil. Ticket Linear VAO-11 ; l'analyse qui fait foi est le commentaire « [BA] Analyse mise à jour » de VAO-6.

**Architecture :** `HomeAssistantClient.fetch_devices()` fait un seul `POST /api/template` (modèle `DEVICES_TEMPLATE`) et renvoie `{entity_id: (device_id, device_name)}` (fonction pure `parse_devices`). `DeviceCache` (`devices.py`) garde ce résultat en mémoire : relu au plus toutes les 10 minutes, ou plus tôt (au plus une fois par minute) quand une entité inconnue apparaît. Seul `/entities` déclenche la lecture ; le cycle de collecte de 60 s ne change pas. En cas d'échec : dernier résultat connu, sinon `devices_known: false`, jamais de 503 pour ça.

**Technique :** Python 3.12, FastAPI, `httpx` déjà présent (aucune nouvelle dépendance). Tests pytest avec `httpx.MockTransport` et une horloge simulée : aucun appel réel à Home Assistant.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, paragraphe « Appareil Home Assistant dans `/entities` (VAO-11, agent) » et tableau « Données lues par l'application ». **Modèles de données :** la base SQLite ne change pas ; seule la forme de `/entities` gagne trois champs (décrite dans la spec).

## Contraintes globales

- Ni merge ni push sans demander. Branche Linear `vaoboo/vao-11-agent-appareil-home-assistant-dans-entities` (depuis `main`). Une tâche = un commit qui commence par « VAO-11 : ». Fichiers ajoutés un par un.
- Jamais `config.toml`, jeton, adresse de Home Assistant ou de l'agent, ni topic ntfy : ni dans le code, ni dans les journaux, ni dans un message.
- Lecture seule : le seul appel ajouté vers Home Assistant est le rendu d'un modèle (lecture).
- Pas de redéploiement du service ReseauAgent dans ce plan : il est fait plus tard par l'agent support, avec l'accord de l'utilisateur.

## Durées estimées

| Tâche | Contenu | Durée estimée |
| --- | --- | --- |
| VAO-11-1 | Tests d'abord, puis `parse_devices`, `fetch_devices`, `DeviceCache` | 1 h 05 |
| VAO-11-2 | Tests d'abord, puis `/entities` avec appareils et câblage dans `main.py` | 40 min |
| VAO-11-3 | Spec (forme de `/entities`, tableau des sources) | 20 min |
| (support) | Redéploiement et vérification `devices_known: true` | 30 min |
| **Total** | | **2 h 35** |

## Tâches

### VAO-11-1 : lecture des appareils et cache

- [x] Tests (rouges d'abord) dans `agent/tests/test_devices.py` : lecture de la réponse du modèle, entité sans appareil (`null`), `name_by_user` prioritaire sur `name`, nom vide ignoré, réponse illisible (non JSON, pas une liste, lignes mal formées ignorées), `fetch_devices` envoie un `POST /api/template` avec le jeton et lève `HaUnreachable` sur 401, 403, délai et réponse illisible ; `DeviceCache` : première lecture, cache de 10 min (horloge simulée), entité inconnue relue au plus une fois par minute, échec sans données (`devices_known` faux), échec avec données (dernier résultat), échecs relus au plus une fois par minute, journaux sans jeton ni adresse.
- [x] `collectors/home_assistant.py` : `DEVICES_TEMPLATE`, `parse_devices`, `fetch_devices` (délai court de 5 s).
- [x] `devices.py` : `DeviceCache.lookup(entity_ids) -> (mapping, known)`.
- [x] `pytest -v` vert, commit « VAO-11 : VAO-11-1 … ».

### VAO-11-2 : `/entities` avec l'appareil

- [x] Tests (rouges d'abord) dans `agent/tests/test_api.py` : chaque entité a `device_id` et `device_name`, la réponse a `devices_known` ; champs existants inchangés ; sans appareils (`get_devices` absent, échec, exception) : champs à `null`, `devices_known: false`, statut 200 ; Home Assistant injoignable donne toujours 503 sans lire les appareils ; le cycle de 60 s ne fait aucun appel `/api/template`.
- [x] `api.py` : paramètre `get_devices` de `create_app`. `main.py` : `DeviceCache(ha.fetch_devices)`.
- [x] `pytest -v` vert, commit « VAO-11 : VAO-11-2 … ».

### VAO-11-3 : documentation

- [x] Spec `app-v3-design.md` : forme de `/entities` et tableau des sources.
- [x] Commit « VAO-11 : VAO-11-3 … ».
- [ ] À reporter par l'utilisateur (fichiers qui portent ses changements non commités) : `agent/README.md` et `doc/superpowers/specs/statistiques-modele-de-donnees.md` (voir le compte rendu dans le ticket).
- [ ] Redéploiement par l'agent support (sauvegarde de `reseau.db`, `pip install -e .`, `nssm restart ReseauAgent`, journaux propres, `/entities` renvoie `devices_known: true`).
