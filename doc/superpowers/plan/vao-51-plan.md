# Plan d'exécution — VAO-51 « Inventaire réseau »

> Source : VAO-51 (Linear, Backlog → à-valider), analyse BA, brainstorming du 14/12/2026.
> Maquette : `doc/superpowers/maquettes/V3.6_maquette_reseau_et_appareils.html`, écrans 1, 3, 4 et 7.
> Dépend de VAO-50 (schéma v3). Ce ticket porte le schéma **v4**.
> À exécuter dans un worktree du dépôt `reseau-maison-opencode` (`.worktrees/vao-51`), branche fournie par Linear.

## 1. Décisions déjà prises (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Source | clients LAN + baux DHCP de la Freebox, aucun balayage actif |
| Droits | l'utilisateur active les droits Réseau/DHCP de l'application Freebox ; jeton inchangé, jamais lu ni affiché |
| Emplacement | carte sur l'Accueil ouvrant un **écran plein** ; pas de cinquième onglet |
| Clé de rapprochement | MAC lue dans le registre d'appareils Home Assistant, puis nom normalisé |
| « Inconnu » | aucun nom d'hôte fourni par la Freebox (le constructeur peut rester visible) |
| Historique | disponibilité par appareil (bandes jour par jour) **et** journal premier/dernier vu |
| Alertes | tout appareil jamais vu, avec son nom ; MAC localement administrées (invités) exclues des alertes ; une notification par cycle, jamais deux fois la même MAC |
| Absence | muet depuis 7 jours → sort du décompte ; purge à 65 jours |
| Sondage | toutes les 5 minutes, pas à chaque cycle |
| Adresse | masquée partout (écran, API app, capture) |

## 2. Modèle de données (schéma v4, après la v3 de VAO-50)

```sql
CREATE TABLE network_devices (
  mac           TEXT PRIMARY KEY,        -- normalisée AA:BB:CC:DD:EE:FF
  hostname      TEXT,                    -- nom DHCP, NULL si absent
  vendor        TEXT,                    -- constructeur (préfixe MAC)
  link          TEXT NOT NULL,           -- 'wired' | 'wifi'
  first_seen_at TEXT NOT NULL,
  last_seen_at  TEXT NOT NULL,
  online        INTEGER NOT NULL,        -- 1 vu au dernier sondage
  ha_device_id  TEXT                     -- rapprochement HA, NULL si aucun
);
CREATE INDEX ix_network_devices_last_seen ON network_devices(last_seen_at);
```

- L'historique de présence réutilise `components` / `current_status` / `component_outages` avec
  `code = 'net:' || mac` et `label = hostname or vendor or 'Appareil inconnu'`.
  Aucune nouvelle table de coupures, donc les cartes Statistiques existantes fonctionnent.
- Composant global `network` (« Recensement réseau ») : `ok` = le sondage a réussi, `detail` = message
  d'erreur lisible si les droits manquent. Il n'entre pas dans le décompte de la bannière (4 composants).
- Migration `v3 → v4` : création des tables, aucune conversion, `PRAGMA user_version = 4`, transaction unique.
  Une base neuve passe directement en v4.

## 3. Contrat d'API

`GET /network` (jeton requis, comme les autres routes)

```json
{
  "available": true,
  "error": null,
  "polled_at": "2026-12-14T23:40:00+01:00",
  "counts": { "total": 28, "wired": 9, "wifi": 19, "new": 2, "unknown": 3, "silent": 11 },
  "devices": [
    { "mac": "…", "name": "Sonos Cuisine", "vendor": "Sonos, Inc.", "link": "wifi",
      "online": false, "unknown": false, "new": false,
      "first_seen_at": "…", "last_seen_at": "…", "component": "net:…", "availability_60": 96 }
  ]
}
```

- `available: false` + `error` lisible quand les droits Réseau/DHCP manquent ; l'app affiche un message
  et un bouton « Réessayer », jamais un écran vide.
- `availability_60` lu dans les mêmes calculs que `/stats/components` (pas de duplication de logique).
- Ne jamais renvoyer l'adresse IP dans cette route : l'app n'en a pas besoin et elle ne doit pas
  apparaître dans une capture.

## 4. Tâches (une tâche = un commit, tests d'abord pour la logique pure)

### Agent Python (`agent/src/reseau_agent/`)

1. **VAO-51 : normalise et identifie une adresse MAC** — `collectors/mac.py`
   normalisation, détection « localement administrée », lecture du préfixe, table de constructeurs
   embarquée (petit dictionnaire, pas de dépendance). Tests unitaires d'abord.
2. **VAO-51 : lit les clients LAN et les baux DHCP de la Freebox** — `collectors/freebox.py`
   deux appels (`/api/v4/lan/browser/pub/`, `/api/v4/dhcp/dynamic_lease/`), fusion par MAC,
   `wired`/`wifi`, nom d'hôte, horodatage. Gestion explicite du 403 « droits insuffisants ».
   Tests sur réponses JSON figées (aucune adresse réelle dans les fixtures).
3. **VAO-51 : rapproche un client réseau d'un appareil Home Assistant** — `collectors/home_assistant.py`
   ajoute les MAC du registre (`device_attr(d, 'connections')`) au rendu existant, `devices.py` les
   conserve, puis rapprochement MAC puis nom normalisé. Tests : MAC trouvée, nom seul, aucun lien.
4. **VAO-51 : schéma v4 et stockage des appareils réseau** — `schema.py`, `store.py`
   table `network_devices`, migration, `upsert_network_devices`, composant `network`,
   composants `net:<mac>`, ouverture/clôture des coupures, absence > 7 jours (`reason = device_absent`),
   purge à 65 jours. Tests : première vue, appareil qui disparaît puis revient, appareil retiré.
5. **VAO-51 : sonde le réseau toutes les 5 minutes** — `main.py`
   horloge de sondage indépendante du cycle, clé de suivi en `kv`, pas de sondage si les droits manquent
   (une tentative par heure maximum), journalisation discrète.
6. **VAO-51 : route `/network`** — `api.py`
   contrat ci-dessus, `available`/`error`, compteurs, `availability_60`, ordre stable
   (nouveaux, puis hors ligne, puis nom). Tests d'API avec jeton et sans jeton.
7. **VAO-51 : notifie un nouvel appareil** — `alerts.py`
   une notification par cycle regroupant les nouveaux, nom dans le message, jamais deux fois la même MAC,
   aucune alerte pour une MAC localement administrée. Tests : premier passage muet (référence),
   doublon, invité filtré.

### Application Android (`android/app/src/main/java/fr/maison/reseau/`)

8. **VAO-51 : modèle et client `/network`** — `NetworkModel.kt`, `ApiClient.kt`
   décodage tolérant (champ absent, liste vide), test unitaire des compteurs et du tri.
9. **VAO-51 : carte « Réseau » sur l'Accueil** — `ui/HomeScreen.kt`, `MainViewModel.kt`
   quatre chiffres (Wi‑Fi, filaires, nouveaux, inconnus), date du dernier recensement, ouverture de l'écran.
10. **VAO-51 : écran Réseau** — `ui/NetworkScreen.kt`, `MainNav.kt` (`Screen.Network`)
    recherche, puces (Tous, Filaire, Wi‑Fi, Nouveaux), bloc « Nouveaux venus », lignes de 68,
    note des 7 jours, états vide / erreur / droits manquants avec « Réessayer ».
11. **VAO-51 : panneau d'un appareil** — `ui/DeviceSheet.kt`
    informations, présence sur 30 jours (barres), coupures, adresse masquée, lecture seule.
12. **VAO-51 : tablette** — `ui/NetworkScreen.kt`, `ui/AdaptiveLayout.kt`
    liste 392 à gauche, détail à droite, ligne choisie en surbrillance, retour système qui ferme
    d'abord le détail ; « Nouveaux venus » ouvre le détail en plein écran puis revient à la position.
13. **VAO-51 : textes et accessibilité** — `res/values/strings.xml`, descriptions
    tous les libellés nouveaux, cibles ≥ 48 dp, pourcentages non portés par la couleur seule.

### Documentation

14. **VAO-51 : spec, plan et modèles** — `doc/superpowers/specs/app-v3-design.md`,
    `doc/superpowers/plan/app-v3.6.md`, `doc/superpowers/specs/reseau-modele-de-donnees.md`,
    section « Changements de la V3.6 » et règles de lecture seule. Fichiers en UTF-8 avec accents.

## 5. Critères d'acceptation

- [ ] L'Accueil affiche « N appareils connectés » et les quatre chiffres, sans adresse.
- [ ] Les droits Freebox absents donnent un message clair et un « Réessayer », pas un écran vide.
- [ ] Un appareil déjà présent au premier passage n'est jamais annoncé comme nouveau.
- [ ] Un appareil vu pour la première fois déclenche **une** notification avec son nom.
- [ ] Un téléphone invité (MAC aléatoire) apparaît dans la liste mais ne notifie pas.
- [ ] Un appareil débranché définitivement sort du décompte après 7 jours et sa coupure est close.
- [ ] Le panneau d'un appareil montre la présence sur 30 jours, calculée par le même code que les composants.
- [ ] Aucune adresse IP dans l'application, les journaux, les tests, les captures ou Linear.
- [ ] Sur tablette : liste à gauche, détail à droite, retour qui ferme le détail d'abord.
- [ ] `testDebugUnitTest` vert ; un seul build par commit ; aucun `pm clear`.

## 6. Risques et parades

| Risque | Parade |
| --- | --- |
| La Freebox ne renvoie pas de nom d'hôte | tout serait « inconnu » : vérifier la réponse réelle avant l'étape 2, prévoir une liste d'exceptions (box, HA, agent) |
| Les droits manquent encore | composant `network` en erreur, pas de plantage, message explicite |
| MAC absentes du registre HA | repli nom normalisé, déjà prévu |
| Volume (28 appareils, 65 jours) | une ligne par appareil et par cycle, purge ; mesure au bout d'une semaine |
| Adresses dans les journaux | ne jamais journaliser le corps de la réponse Freebox, seulement des compteurs |

## 7. Estimation

Agent 3 j · application 2 j · documentation et parcours téléphone + tablette 1 j → **≈ 6 jours**.
À mener **après** VAO-50 (v3) et **jamais en parallèle** de VAO-52 (mêmes fichiers d'agent, deux migrations).
