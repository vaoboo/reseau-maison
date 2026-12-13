# Agent : aucun jeton dans `/entities` (VAO-48) : plan de réalisation

> **Pour les agents :** sous-skill requis : superpowers:executing-plans. Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** la carte « Attributs » du Détail montre tous les attributs renvoyés par Home Assistant, dont des jetons d'accès (`access_token` d'une caméra, `entity_picture` avec `token=` ou `authSig=`, adresse de flux avec identifiants). L'agent ne doit plus les envoyer. Ticket Linear VAO-48.

**Architecture :** `normalize_entity` (`agent/src/reseau_agent/entities.py`, utilisé par `/entities`) filtre les attributs avant de les renvoyer, sans modifier l'entrée brute reçue de Home Assistant. L'application ne change pas : elle affiche ce qu'elle reçoit.

**Règle :**

- un attribut dont le nom contient `token`, `password`, `secret` ou `api_key` (casse ignorée) est retiré ;
- une valeur texte qui contient `token=` ou `authSig=` (casse ignorée), ou une URL avec identifiants (`schéma://utilisateur:motdepasse@…`), est retirée ;
- la règle vaut aussi dans les listes et les dictionnaires imbriqués : l'élément concerné est retiré en entier, le reste est gardé ;
- les autres attributs, `friendly_name` et `unit` sont inchangés.

**Technique :** Python 3.12, module standard `re` (aucune nouvelle dépendance). Tests pytest avec des jetons inventés.

**Spec :** `doc/superpowers/specs/app-v3-design.md`, paragraphe « Détail d'une entité », carte « Attributs ». **Modèles de données :** aucun changement (aucun document ne décrit le contenu de `attributes` ; la forme de `/entities`, `/status`, `/stats/*` et la base SQLite ne changent pas).

## Contraintes globales

- Ni merge ni push sans demander. Branche `vaoboo/vao-48-detail-carte-attributs-les-jetons-dacces-des` (depuis `main`). Une tâche = un commit qui commence par « VAO-48 : ». Fichiers ajoutés un par un.
- Jamais `config.toml`, jeton, adresse de Home Assistant ou de l'agent, ni topic ntfy : ni dans le code, ni dans les tests, ni dans un message.
- Pas de redéploiement du service ReseauAgent dans ce plan : il est fait plus tard, avec l'accord de l'utilisateur.

## Durées estimées

| Tâche | Contenu | Durée estimée |
| --- | --- | --- |
| VAO-48-1 | Plan et spec | 10 min |
| VAO-48-2 | Tests d'abord, puis filtre des attributs dans `normalize_entity` | 20 min |
| **Total** | | **30 min** |

## Tâches

### VAO-48-1 : plan et spec

- [x] Ce plan ; spec : remplacer « Rien n'est masqué (sauf `friendly_name`…) » par la règle. Commit « VAO-48 : VAO-48-1 … ».

### VAO-48-2 : filtre des attributs

- [ ] Tests (rouges d'abord) dans `agent/tests/test_entities.py` : noms d'attributs secrets, valeurs avec `token=` ou `authSig=`, URL avec identifiants, listes et dictionnaires imbriqués, attributs ordinaires inchangés (dont une URL sans identifiants et une adresse de courriel), `friendly_name` et `unit` inchangés, entrée brute non modifiée.
- [ ] `entities.py` : filtre récursif appelé par `normalize_entity`.
- [ ] `pytest` vert, commit « VAO-48 : VAO-48-2 … ».
