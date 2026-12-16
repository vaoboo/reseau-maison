# Plan d'exécution - VAO-69 « Retirer les appareils hors ligne de l'écran Réseau »

> Source : VAO-69 (Linear), analyse BA du 16/12/2026 (`[BA] Analyse (mise à jour)`).
> Décisions utilisateur du 16/12/2026 : retirer complètement les appareils hors ligne (pas de puce « Hors ligne ») ; les compteurs ne comptent que les appareils en ligne.
> Worktree `vao-69-hors-ligne`, branche `vaoboo/vao-69-retirer-les-appareils-hors-ligne-sur-l-ecran`.

## 1. Décisions déjà prises (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Affichage | un appareil `online = false` disparaît de l'écran Réseau, sur toutes les puces |
| Puce | pas de puce « Hors ligne » |
| Compteurs | résumé de l'écran Réseau et carte Scan de l'Accueil calculés sur les seuls appareils en ligne |
| Agent | aucun changement : `/network` continue de tout renvoyer, l'application filtre |
| Modèle de données | aucun changement (ni agent, ni API, ni base SQLite, ni modèle de l'application) |
| Retour en ligne | un appareil qui se reconnecte réapparaît au prochain chargement de l'écran |

## 2. Ce qui existe aujourd'hui

- `android/app/src/main/java/fr/maison/reseau/ui/NetworkScreen.kt:90-106` : le résumé
  (`network_summary`) utilise `response.counts`, la liste `sortNetworkDevices(response.devices, filter)`.
- `android/app/src/main/java/fr/maison/reseau/NetworkModel.kt:60-75` : `NetworkFilter` et
  `sortNetworkDevices`, testés par `NetworkModelTest.kt` (fichier suivi, **interdit de modification**).
- `android/app/src/main/java/fr/maison/reseau/ui/MainNav.kt:218` : la carte Scan de l'Accueil affiche
  `r.value.counts.total`.
- L'agent renvoie `online: false` pour les appareils hors ligne (`agent/src/reseau_agent/network.py`).

## 3. Approche

Deux fonctions pures **nouvelles** dans `NetworkModel.kt`, à côté des existantes (aucun test suivi modifié,
TDD strict oblige) :

- `fun onlineNetworkDevices(devices: List<NetworkDevice>): List<NetworkDevice>` - ne garde que `online`.
- `fun onlineNetworkCounts(devices: List<NetworkDevice>): NetworkCounts` - recompte sur les seuls
  appareils en ligne : `total`, `wired`, `wifi`, `new` (nouveau et en ligne), `unknown`, `silent = 0`
  (un appareil silencieux depuis 7 jours est hors ligne par définition).

`NetworkScreen` et `MainNav` les consomment ; `sortNetworkDevices`, `NetworkFilter` et le champ
`counts` de `NetworkResponse` ne changent pas (le champ reste décodé pour compatibilité, il n'est plus
affiché).

## 4. Tâches

### Tâche 1 : filtrage et comptage purs

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/NetworkModel.kt`,
`android/app/src/test/java/fr/maison/reseau/NetworkOnlineModelTest.kt` (nouveau).

Écrire d'abord les tests (rouge), puis implémenter :

1. `removesOfflineDevicesFromEveryFilter` : une liste avec 2 en ligne et 2 hors ligne ; pour chaque
   puce (`All`, `Wired`, `Wifi`, `New`), `sortNetworkDevices(onlineNetworkDevices(devices), chip)`
   ne contient aucun appareil hors ligne.
2. `keepsOnlineDevicesInTheExistingOrder` : même ordre que `sortNetworkDevices` sur les seuls en ligne
   (nouveaux d'abord, puis nom).
3. `countsOnlyOnlineDevices` : `onlineNetworkCounts` donne total/filaires/Wi-Fi/nouveaux/inconnus
   calculés sur les appareils en ligne seulement (`silent = 0`).
4. `emptyWhenEverythingIsOffline` : tout hors ligne → liste vide et compteurs à zéro.

Commandes (depuis `android\`) : `.\gradlew.bat testDebugUnitTest`.
Commit : `VAO-69 : filtre les appareils hors ligne de l'inventaire`.

### Tâche 2 : brancher l'écran Réseau et la carte Scan

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/NetworkScreen.kt`,
`android/app/src/main/java/fr/maison/reseau/ui/MainNav.kt`,
`doc/superpowers/specs/app-v3-design.md` (une ligne dans la section VAO-51), ce plan (cases cochées).

1. `NetworkScreen` : `val online = onlineNetworkDevices(response.devices)`,
   `val c = onlineNetworkCounts(response.devices)`, liste
   `sortNetworkDevices(online, filter)` (état vide `network_empty` conservé).
2. `MainNav.kt:218` : `is ApiResult.Ok -> r.value.takeIf { it.available }?.let { onlineNetworkCounts(it.devices).total }`.
3. Spec : ajouter « Depuis VAO-69, les appareils hors ligne ne sont ni affichés ni comptés sur l'écran Réseau ni sur la carte Scan de l'Accueil ; `/network` les renvoie toujours. »
4. Vérifier `.\gradlew.bat testDebugUnitTest assembleDebug` (vert), cocher les cases du plan.
   Commit : `VAO-69 : écran Réseau et carte Scan sans appareils hors ligne`.

## 5. Critères d'acceptation (repris de Benoua)

- [x] Aucun appareil hors ligne visible sur l'écran Réseau, quelle que soit la puce.
- [x] Le résumé de l'écran et le compteur de la carte Scan ne comptent que les appareils en ligne.
- [x] Un appareil qui repasse en ligne réapparaît au prochain chargement.
- [x] Écran vide propre quand tous les appareils sont hors ligne.
- [x] `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; tests existants inchangés.

## 6. Risques

- `NetworkModelTest.kt` encode l'ancien comportement (il attend un appareil hors ligne dans le filtre Wi-Fi) :
  ne pas le toucher, les nouvelles fonctions vivent à côté.
- Le champ `counts` de la réponse n'est plus affiché : le décodage reste, aucune suppression côté agent.
- L'écran Réseau ne s'auto-rafraîchit pas (comportement existant, hors périmètre).
