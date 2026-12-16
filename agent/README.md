# Agent réseau maison

Service Windows (Python 3.12) qui, toutes les 60 s, vérifie Home Assistant, la
Freebox et les prises/lampes Tapo, stocke les résultats dans SQLite, expose une
API HTTP (`/status`, `/entities`, `/stats/*`) protégée par jeton, et envoie une alerte ntfy
si Home Assistant reste hors ligne.

## Installation

```powershell
cd agent
py -3.12 -m venv .venv
.venv\Scripts\python -m pip install -e ".[dev]"
copy config.example.toml config.toml   # puis éditer config.toml (jamais commité)
.venv\Scripts\python -m pytest -v
```

Lancement manuel : `.venv\Scripts\python -m reseau_agent.main --config config.toml`

Au premier lancement manuel, Windows affiche une fenêtre de pare-feu pour
`python.exe` : **refuser** (ou supprimer ensuite la règle « python.exe » créée
dans le Pare-feu Windows Defender). Cette règle autoriserait l'agent depuis
n'importe quel réseau et annulerait la règle LAN/VPN décrite plus bas.

## Adresse d'écoute (`bind_host`)

L'API ne doit écouter que sur l'adresse LAN du PC : mettre dans `bind_host`
l'adresse IP du PC sur le réseau local (ex. `192.168.1.10`), pas `0.0.0.0`
(l'agent journalise un avertissement dans ce cas). Pour que cette adresse ne
change pas, réserver un bail DHCP fixe pour le PC dans Freebox OS
(Paramètres de la Freebox, DHCP, baux statiques). Les clients VPN atteignent
cette adresse via le routage de la Freebox.

## Générer le jeton de l'agent et le canal ntfy

```powershell
python -c "import secrets; print(secrets.token_urlsafe(16))"
```

Lancer la commande deux fois : une valeur pour `api_token`, une autre pour
`ntfy_topic` (le nom du canal sert de secret : le choisir difficile à deviner).
Sur le téléphone, s'abonner à ce canal dans l'application ntfy.

## Autoriser l'application sur la Freebox (une seule fois)

Depuis le réseau local, remplacer `v<x>` par la version d'API renvoyée par
`http://mafreebox.freebox.fr/api_version` (ex. `v8`).

```python
import httpx, time
base = "http://mafreebox.freebox.fr/api/v8/"
r = httpx.post(base + "login/authorize/", json={
    "app_id": "reseau.maison.agent", "app_name": "Agent reseau maison",
    "app_version": "0.1.0", "device_name": "PC maison"}).json()
app_token, track_id = r["result"]["app_token"], r["result"]["track_id"]
print("Valider sur l'écran de la Freebox (flèche droite)...")
while True:
    status = httpx.get(base + f"login/authorize/{track_id}").json()["result"]["status"]
    print(status)
    if status != "pending":
        break
    time.sleep(2)
print("app_token =", app_token)  # à conserver : freebox_app_token
```

Le statut doit passer à `granted` après appui sur le bouton de la box. Reporter
`app_id` dans `freebox_app_id` et `app_token` dans `freebox_app_token`. Ne
partagez jamais ce jeton.

## Jeton Home Assistant

Dans Home Assistant : profil utilisateur, onglet Sécurité, « Jetons d'accès
longue durée », créer un jeton et le copier dans `ha_token`. Lister dans
`tapo_entities` les `entity_id` des appareils Tapo à surveiller.

## Source Deco (optionnelle)

Le mesh TP-Link Deco peut alimenter l'inventaire réseau en plus de la Freebox.
Deux clés de `config.toml` (bloc documenté dans `config.example.toml`) :

- `deco_host` : adresse de l'unité principale du mesh (ex. `192.168.1.21`) ;
- `deco_password` : mot de passe administrateur du Deco, **jamais commité**.

La source est éteinte quand les deux valeurs sont vides (comportement par
défaut) ; renseigner une seule des deux empêche le démarrage de l'agent. Une
seule session administrateur existe sur le Deco : pendant que l'agent
l'interroge, l'application Deco mobile peut être déconnectée.

## Statistiques : clés de configuration et migration

Trois clés optionnelles de `config.toml` pilotent l'historique :

- `entity_exclude` (liste, vide par défaut) : motifs `entity_id` (style
  `fnmatch`, sensibles à la casse, ex. `["sensor.*_rssi", "update.*"]`) des
  entités Home Assistant à ne pas historiser.
- `keep_days` (entier > 0, 65 par défaut) : nombre de jours d'historique
  conservés ; la purge tourne chaque nuit à 03:00.
- `timezone` (nom IANA, `Europe/Paris` par défaut) : fuseau utilisé pour les
  statistiques par jour ; un nom inconnu empêche le démarrage.

Migration automatique : au premier démarrage de cette version, l'agent convertit
la base v1 existante au schéma v2 (intervalles de coupure, périodes
d'observation et échantillons de débit recalculés à partir de l'historique). La
table `checks` est conservée intacte. Aucune action manuelle n'est nécessaire ;
il est prudent de copier `reseau.db` avant la mise à jour. La base v1 porte
`user_version` 0 (la v1 ne le fixait pas) ; après migration il vaut 2. L'agent
dépend du paquet `tzdata` (installé avec `pip install -e .`) : sous Windows,
sans lui, le fuseau `Europe/Paris` est introuvable.

L'historique ne compte que le temps pendant lequel l'agent tourne : après un
arrêt ou une veille du PC de plus de 3 minutes, la période est fermée et les
coupures ouvertes sont closes avec le motif `agent_stopped`.

### API de statistiques

Lecture seule, même jeton Bearer. `days` : entier >= 1 (sinon 422), 65 par
défaut, plafonné à `keep_days`.

- `GET /stats/components` : `freebox`, `home_assistant` et `tapo` (pas `agent`).
- `GET /stats/box` : disponibilité de la Freebox et vitesses par jour.
- `GET /stats/entities?limit&offset` : `limit` 500 par défaut, 1000 au plus.
- `GET /stats/entities/{entity_id}` : coupures et série par jour ; 404
  `{"error": "entity_not_found"}` si l'entité est inconnue.

Sans service de statistiques, ces routes répondent 503
`{"error": "stats_unavailable"}`. Le débit de ligne de la Freebox est lu dans
les champs `bandwidth_down` et `bandwidth_up` : à confirmer sur la box réelle
(absent, il reste vide sans mettre la Freebox en panne).

## Mise à niveau v1 → v2

À suivre dans cet ordre :

1. Ne rien arrêter encore. Sauvegarder `reseau.db` (une simple copie du fichier).
2. Juste après la fusion, dans `agent/`, lancer
   `.venv\Scripts\python -m pip install -e .` AVANT tout redémarrage : cela
   installe `tzdata`, sans quoi le service ne démarre plus
   (`ZoneInfo('Europe/Paris')` échoue au chargement de la configuration).
3. Dans votre `config.toml`, mettre `keep_days = 65` ou retirer la ligne (une
   valeur 60 explicite garde 60 jours). C'est à vous de le faire : rien ne
   modifie ce fichier à votre place.
4. Redémarrer le service : `nssm restart ReseauAgent` (console administrateur).
5. Vérifier les journaux, `PRAGMA user_version` = 2, `/status` et
   `/stats/components`.

Le premier démarrage migre les données v1 (quelques secondes) et conserve la
table `checks`.

## Service Windows (NSSM)

Installer [NSSM](https://nssm.cc), puis dans un PowerShell administrateur :

```powershell
.\scripts\install_service.ps1 -AgentDir D:\Outils\Dev\Projet_Monitor\reseau-maison\agent -Nssm C:\Tools\nssm\nssm.exe
nssm start ReseauAgent
```

Les journaux sont écrits dans `agent\logs\agent.out.log` et `agent.err.log`
(rotation en cours d'exécution à 5 Mo). Les journaux Python (module `logging`,
alertes, erreurs de collecte) vont dans `agent.err.log`. Après un changement de
`config.toml` : `nssm restart ReseauAgent`.

## Pare-feu Windows

Autoriser le port uniquement depuis le LAN et le sous-réseau du VPN.
Les valeurs ci-dessous sont des exemples à remplacer : le sous-réseau réel des
clients OpenVPN est affiché dans Freebox OS (Paramètres de la Freebox, Serveur
VPN, OpenVPN, plage d'adresses des clients) ; `10.8.0.0/24` n'est qu'un
exemple.

```powershell
New-NetFirewallRule -DisplayName "Agent reseau maison" -Direction Inbound `
  -Protocol TCP -LocalPort 8765 -Action Allow `
  -RemoteAddress 192.168.1.0/24,10.8.0.0/24
```

## Vérification

```bash
curl -H "Authorization: Bearer <jeton>" http://<ip-pc>:8765/status
```

La réponse contient 4 composants : `freebox`, `home_assistant`, `tapo`, `agent`.
Sans jeton, l'agent répond 401. Statistiques : même commande avec
`/stats/components` (3 composants).
