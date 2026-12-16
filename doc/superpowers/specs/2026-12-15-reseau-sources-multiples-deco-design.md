# Sources réseau multiples : le mesh Deco dans l'inventaire

Date : 2026-12-15 · Statut : proposé, à approuver avant le plan.

## Intention et pourquoi

L'écran Réseau ne montre aujourd'hui que ce que voit la Freebox : clients LAN et baux DHCP, fusionnés par MAC. Le mesh Deco (S1900 et ses unités) connaît ses propres appareils, avec les noms que l'utilisateur leur a donnés dans l'app Deco, et certains peuvent ne jamais remonter à la Freebox. L'utilisateur veut que ces appareils alimentent le même écran Réseau, et que la source soit configurable par lui-même.

Résultat attendu : un seul inventaire, alimenté par plusieurs sources, sans doublon (fusion par MAC), sans jamais exposer une adresse IP.

## Objectifs

- Le Deco principal devient une source de l'inventaire réseau de l'agent. Une seule connexion suffit : son `client_list` couvre les appareils de toutes les unités du mesh.
- Source configurée dans `config.toml` ; éteinte quand elle n'est pas configurée (comportement actuel inchangé).
- Fusion par MAC avec la Freebox : un appareil vu par les deux n'apparaît qu'une fois.
- Aucune adresse IP stockée, journalisée ni renvoyée par l'API. L'application Android n'a pas besoin de changer.
- Lecture seule : l'agent ne fait que lire le Deco.

## Non-objectifs

- Écrire sur le Deco (bloquer un appareil, rebooter, changer le Wi-Fi).
- Configurer la source depuis l'app : la configuration vit dans `config.toml` (choix de l'utilisateur, 2026-12-15).
- Supporter d'autres marques de routeurs maintenant ; la fusion par MAC accepte d'autres sources plus tard sans refonte.
- Afficher la topologie (quel appareil sur quelle unité Deco) dans l'app.
- Suivre les unités Deco elles-mêmes comme des appareils de l'inventaire.

## Anti-objectifs

- Un Deco injoignable ne doit jamais vider l'écran Réseau ni empêcher la collecte Freebox : chaque source est isolée.
- Le mot de passe Deco ne doit apparaître ni dans les logs, ni dans `/status`, ni dans `/network`, ni dans un commit ou un ticket.

## Contraintes

- Windows, Python 3.12, `httpx` et `asyncio` déjà présents.
- `pycryptodome` ajoutée aux dépendances de l'agent pour l'AES (décision utilisateur du 2026-12-15). Le RSA se fait avec la même bibliothèque, comme dans le dépôt de référence.
- Le firmware S1900 parle la « session externe » héritée des Deco de la série S. Vérifié le 2026-12-15, sans identifiants : `POST /?code=7&asyn=1` répond 401 avec le défi, tandis que `/cgi-bin/luci/;stok=/login?form=keys` répond 404.
- Une seule session administrateur à la fois sur le Deco : pas de rafale de connexions, backoff après un échec d'authentification.
- TDD strict (hooks du dépôt) : un nouveau test avant le code applicatif.
- La règle « aucune adresse IP » reste entière : le Deco en renvoie, on les jette.

## Approches

1. **Collecteur direct dans l'agent (retenue)** : adapter la logique du dépôt MIT `amosyuen/ha-tplink-deco` (session héritée comprise) dans `collectors/deco.py`, avec `pycryptodome`. Avantages : autonome, config locale, indépendant de Home Assistant. Coût : porter la crypto et quelques dizaines de lignes de code.
2. **Passer par Home Assistant** : installer l'intégration Deco sur le Raspberry Pi et lire les `device_tracker`. Rejetée : dépend de HACS et de Home Assistant, la config du compte Deco vivrait dans HA et non dans `config.toml`.
3. **Réutiliser un paquet PyPI** (`tplink-deco-api`, `tplinkrouterc6u`) : rejetée. Le premier demande Python 3.14 + `cryptography` et parle l'API LuCI récente, incompatible avec le S1900 ; le second tire `requests`, `pycryptodome` et `macaddress` et ne garantit pas le S1900.

## Design

### 1. Configuration (`config.toml`)

```toml
# Optionnel : source Deco. Les deux vides = source éteinte.
deco_host = "192.168.1.21"      # adresse de l'unité principale du mesh
deco_password = "REMPLACER"     # mot de passe propriétaire, jamais commité
```

- `Config` gagne `deco_host: str = ""` et `deco_password: str = ""` (même style que `freebox_*`).
- Validation : si une seule des deux valeurs est remplie → `ValueError`. Types `str` vérifiés comme les autres champs.
- `config.example.toml` documente le bloc avec des valeurs d'exemple.

### 2. Collecteur Deco (`agent/src/reseau_agent/collectors/deco.py`)

Classe `DecoCollector(host, password, http)`, état de session conservé entre les cycles.

Connexion (session externe héritée) :
1. `POST /?code=7&asyn=1` → texte 401 avec le défi (5 lignes).
2. `POST /?code=16&asyn=0`, data `enable`.
3. `POST /?code=16&asyn=0`, data `get` → exposant et module RSA (hex), numéro de séquence.
4. `id = security_encode(défi, md5(password), alphabet)` - l'alphabet est la 5e ligne du défi.
5. `POST /?code=7&asyn=0&id=<id>`, data = mot de passe chiffré RSA.
6. `POST /?code=16&asyn=0&id=<id>`, data `set <RSA("k=<clé>&i=<iv>")>`.

Lecture : `POST /admin/client?form=client_list&id=<id>` avec `data=sign=<signature>&data=<payload AES>` (AES-CBC, base64). Le payload JSON doit porter `params.device_mac="default"` (vérifié sur le vrai S1900 le 2026-12-16 : sans `params`, le firmware répond `error_code=-1` sans `client_list`). Le préfixe LuCI `/cgi-bin/luci` de la documentation du firmware est réécrit en `/admin` par la session externe du S1900. La réponse est déchiffrée puis décodée en JSON (`result.client_list`).

Analyse de chaque client : MAC normalisée (réutiliser `collectors/mac.py`), `name`, `online`, `connection_type` → `link` (`wired` ou `wifi`). L'IP est ignorée à la lecture : elle ne quitte jamais le collecteur.

Un client listé hors ligne est conservé dans l'instantané avec `online = false`, comme les clients inactifs de la Freebox aujourd'hui : une déconnexion se voit tout de suite dans l'écran Réseau, et seuls les appareils qu'aucune source ne liste plus sortent du décompte après 7 jours.

Erreurs, toujours en état propre (`NetworkSnapshot([], now, False, message)`) :
- mot de passe refusé → « Deco : mot de passe refusé », nouvel essai après 1 h ;
- injoignable → « Deco injoignable », nouvel essai au cycle suivant (5 min) ;
- réponse illisible → « Deco : réponse illisible » ;
- 401/403 en cours de session → une seule reconnexion, puis erreur.

### 3. Fusion par MAC (`network.py`)

Nouvelle fonction pure `merge_snapshots(snapshots)` → `NetworkSnapshot` :
- un appareil par MAC normalisée ;
- nom d'hôte : nom Deco (choisi par l'utilisateur) > nom Freebox > vide (le fabricant sert au libellé d'affichage, comme aujourd'hui) ;
- fabricant : première valeur non nulle ;
- lien : `wifi` si une source le dit Wi-Fi, sinon `wired` - le Deco connaît la bande réelle, la Freebox locale met `wired` par défaut sur les baux ;
- en ligne : vrai si une source le voit en ligne ; dernière vue = la plus récente ;
- `ok` : vrai si au moins une source a répondu ; sinon `error` concatène les erreurs (« Freebox : … · Deco : … »).

Un appareil absent pendant 7 jours sort du décompte et sa coupure est clôturée, comme aujourd'hui ; la purge à 65 jours ne change pas.

### 4. Cycle de collecte (`main.py`)

`maybe_poll_network` interroge les sources activées en parallèle, chacune isolée par `_isolated`. La cadence réseau reste de 5 minutes. Le backoff « droits Freebox » existant est conservé ; un backoff équivalent (1 h) s'ajoute pour une authentification Deco refusée. Sans `deco_host`, rien ne change.

Premier sondage réussi d'une source : référence silencieuse. Les appareils qu'elle découvre sont ajoutés à `network_seen_macs` sans notification, et insérés avec un `first_seen_at` reculé de 25 h pour qu'ils n'apparaissent pas non plus dans le filtre « Nouveaux venus » de l'écran (choix de l'utilisateur : silence complet). Ensuite, un appareil réellement nouveau alerte et se marque comme aujourd'hui. `first_seen_at` n'est utilisé que pour ce badge, aucun autre écran ne l'affiche.

### 5. API `/network`

Contrat inchangé pour l'app, avec en plus un champ optionnel `sources: [{name, ok, error, polled_at}]` pour diagnostiquer une source en panne. L'app l'ignore (`ignoreUnknownKeys = true` dans `ApiClient.kt`) et n'a pas besoin d'évoluer.

### 6. Modèle de données

Aucun changement de schéma (`user_version` reste 4). `network_devices` (mac, hostname, vendor, link, first_seen_at, last_seen_at, online, ha_device_id) porte déjà tout. Le rapprochement HA par MAC (`match_network_devices`) n'est pas branché sur le chemin de sondage actif aujourd'hui ; ce plan ne le branche pas, les appareils Deco comme Freebox restent donc sans `ha_device_id` tant qu'un ticket dédié ne s'en occupe pas. La documentation du modèle de données précise que l'inventaire a désormais plusieurs sources.

### 7. Tests (TDD)

- `test_deco_collector.py` : faux routeur via `httpx.MockTransport` (défi, enable, clés, login, `client_list` chiffré avec une clé AES fixe). Cas : nominal (MAC, nom, lien, en ligne), IP jamais exposée, MAC invalide ignorée, mot de passe refusé, reconnexion après 401, injoignable, réponse illisible, mot de passe absent des logs.
- `test_network_merge.py` : priorité du nom, Wi-Fi qui prime sur filaire, en ligne si une source le voit, succès partiel, erreurs combinées.
- `test_config.py` : champs Deco optionnels, config partielle refusée, mauvais types refusés.
- `test_cycle.py` : sans Deco configuré, comportement strictement inchangé ; avec Deco, appareils fusionnés.
- Aucun test ne contacte un vrai routeur.

### 8. Déploiement et configuration

- `pip install -e .` dans `agent/` (pycryptodome ajoutée aux dépendances), puis redémarrage de l'agent.
- L'utilisateur remplit `deco_host` et `deco_password` lui-même dans `config.toml` - jamais dans la conversation, un ticket ou un commit.
- À savoir : une seule session admin à la fois ; quand l'agent se connecte, l'app Deco mobile peut être déconnectée. La création d'un compte gestionnaire dédié est recommandée quand le firmware l'accepte.

### 9. Ce qui reste à vérifier en premier (spike avec le vrai S1900)

- Champs exacts de `client_list` sur le S1900 (nom, en ligne, type de connexion) et comportement avec plusieurs unités.
- Compte propriétaire ou gestionnaire accepté ; verrouillage après combien d'essais ratés.
- Ajuster le backoff selon ce que le firmware tolère réellement.

### 10. Décisions prises avec l'utilisateur

- Configuration dans `config.toml` uniquement, l'app ne change pas (2026-12-15).
- Ajouter `pycryptodome` à l'agent (2026-12-15).
- Premier sondage Deco silencieux : ni notification, ni badge « nouveau » (2026-12-15).

### 11. Appels du constructeur (à vérifier à la lecture)

- Les clients Deco listés hors ligne entrent dans l'inventaire avec `online = false`, par cohérence avec les clients inactifs de la Freebox : une déconnexion se voit immédiatement au lieu d'attendre 7 jours.
- Le rapprochement HA ↔ réseau n'est pas branché dans ce plan : il ne l'est déjà pas sur le chemin de sondage actif, et ce n'est pas nécessaire à l'écran Réseau.
- Le seuil de backoff après un mot de passe Deco refusé est fixé à 1 h, comme les droits Freebox insuffisants ; le spike sur le vrai routeur pourra l'ajuster.

