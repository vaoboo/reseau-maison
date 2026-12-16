# Vérifications V3 sur le téléphone

## VAO-71 — Accueil : rangée « Réseau » (16/12/2026, version 3.8 / code 13)

APK debug 3.8 (branche `vaoboo/vao-71-accueil-renommer-scan-en-reseau-version-38`, depuis `feat/v3.7` 4dbf2fc) installé en `install -r` sur les deux appareils (données conservées). Tests unitaires et `assembleDebug` verts. Parcours ciblé tablette d'abord (référence Expanded), puis Galaxy S25. Captures dans `ui-captures/` (non commitées) ; réglages restaurés après les tests (tablette : rotation automatique 1/1, verrouillage `wm` libéré ; `uimode night auto` sur les deux appareils).

| Écran | Appareil / thème | Constat |
| --- | --- | --- |
| Accueil, rangée réseau | Tab S6 Lite paysage Expanded, clair et sombre | OK : la rangée est titrée « Réseau » au lieu de « Scan », sous-titre inchangé (« 113 appareils connectés · Agent : en ligne · Dernier succès il y a … »), chevron conservé (`tab-v38-accueil-clair`, `tab-v38-accueil-sombre`). |
| Écran Réseau (destination) | Tab S6 Lite, clair | OK : titre « Réseau » inchangé, liste et puces inchangées (`tab-v38-reseau-clair`). |
| Accueil, rangée réseau | Galaxy S25, Compact, clair | OK : rangée titrée « Réseau », sous-titre tronqué à l'affichage comme avant (`s25-v38-bas5`) ; appui ouvre l'écran « Réseau » (`s25-v38-reseau5`). |
| Logcat | S25 et tablette | Aucune erreur `AndroidRuntime:E` pendant les parcours. |

Aucun écart VAO-71. Hors périmètre inchangé : VAO-69 (contenu de l'écran Réseau, In Progress) se rebasera après ce merge.

## VAO-20 — Tablette Expanded, sélecteur/KPI bornés et panneau vide (16/12/2026, base 3.7 / code 12)

APK debug construit depuis `feat/v3.7` (6116043) + commits VAO-20 (e6b4682, 35fb531, 02029af, cb17bce, 43c9d36), installé en `install -r` sur les deux appareils (données conservées, jamais de `pm clear`). Tests unitaires et `assembleDebug` verts sur cette base. Parcours ciblé tablette d'abord (cible Expanded), puis S25. Captures dans `ui-captures/` (non commitées, ignorées par `.gitignore` avec `ui_preview.png`). Réglages de la tablette restaurés après les tests : rotation automatique 1/1, verrouillage `wm` libéré, `uimode night auto` sur les deux appareils.

| Écran | Appareil / thème | Constat |
| --- | --- | --- |
| Accueil, cartes KPI | Tab S6 Lite paysage Expanded, clair et sombre | OK : les deux cartes font environ 200 dp chacune (≤ 320 dp), dans la colonne de gauche des deux colonnes (`tab-v20-accueil-clair`, `tab-v20-accueil-sombre`). |
| Statistiques, sélecteur de période | Tab S6 Lite paysage Expanded, clair et sombre | OK : sélecteur borné à 320 dp aligné à gauche au lieu de toute la largeur (segments mesurés ~142 px à 213 dpi), cartes inchangées (`tab-v20-stats`, `tab-v20-stats-sombre`). |
| Entités, panneau droit vide | Tab S6 Lite paysage Expanded, clair et sombre | OK : icône de liste, « Choisis une entité », résumé qui suit les puces (« 57 entités · 57 indisponibles » en Indisponibles, « 484 entités · 57 indisponibles » en Toutes) et bouton « Voir les indisponibles » zone ≥ 48 dp qui recoche Indisponibles sans type (`tab-v20-entites-pane5`, `tab-v20-entites-toutes5`, `tab-v20-entites-indispo5`, `tab-v20-entites-sombre`). |
| Rotation | Tab S6 Lite | Portrait (Medium) rendu en début de session et paysage (Expanded) ensuite, sans plantage. Le retour forcé en portrait en fin de session n'a pas été obtenu par les réglages (tablette physiquement en paysage, capteur) : les deux orientations ont été rendues sans erreur pendant la session. |
| Statistiques / Détail | Galaxy S25, Compact, clair | OK inchangé : sélecteur toujours pleine largeur en Compact, Détail plein écran sans barre du bas, retour normal (`s25-v20-stats-clair`, `s25-v20-detail-clair`). |
| Logcat | S25 et tablette | Aucune erreur `AndroidRuntime:E` pendant les parcours. |

Écart trouvé et corrigé pendant le test : au premier passage, le panneau vide n'affichait que le titre (le résumé calculé dans un `remember(entitiesState, …)` de la branche Entités ne se recalculait pas) ; calcul direct à la composition (commit 43c9d36), puis, après la revue Pierre de la PR #27, résumé mémoïsé sur les lignes extraites de l'état (`remember(pickRows, filter, query)`, même pattern qu'`EntitiesScreen`) avec wraps des lignes > 120 caractères — retesté OK sur la tablette sombre (`tab-v20-pierre-pane`, `tab-v20-pierre-indispo`). Aucun autre écart VAO-20. Hors périmètre, déjà tracé : rangée « Appareils suivis » à 0/0 avec pastille « En ligne » (VAO-68).

## V3.7 — Galaxy S25 et Galaxy Tab S6 Lite (15/12/2026, version 3.7 / code 12)

APK debug 3.7 (branche `feat/v3.7`) installé en `install -r` sur les deux appareils (données conservées). Tests unitaires Android verts, build debug vert, suite agent Python 340 passed. Captures dans `ui-captures/` (non committées) ; aucune capture de l'écran Réglages n'est conservée ni jointe.

| Écran | Appareil | Constat |
| --- | --- | --- |
| Accueil | S25 (thème sombre du système) | OK : titre « VaoHome_IA », bannière « Tout est en ligne », section unique « Appareils » — Freebox, Home Assistant, Appareils Tapo, Agent sur le PC, rangée « Scan » intégrée (« N appareils connectés »), puis « Appareils suivis ». Aucune carte « Scan » séparée (`v37-s25-accueil`, `v37-s25-accueil-bas`). |
| Réseau (depuis Scan) | S25 | OK : la rangée Scan ouvre l'écran Réseau, retour normal (`v37-s25-reseau`). |
| Statistiques | S25 | OK pour les cartes existantes. Au premier passage, la rangée agent (VAO-56) était absente : l'agent PC tournait encore sur l'ancien code (dégradation propre, aucun plantage, `v37-s25-stats`). Après mise à jour de `agent/` vers le `main` 47ba928 et redémarrage du service `ReseauAgent`, la rangée agent s'affiche (vérifié sur la tablette, même build). |
| État agent (rangée Scan) | S25/tablette | Après redémarrage de l'agent sur le code du `main` : la rangée Scan affiche « Agent : en ligne · Dernier succès il y a … » sous la synthèse réseau (vérifié sur la tablette). Avant redémarrage, synthèse seule, comme prévu chez un agent plus ancien. |
| Installation / version | S25 et tablette | OK : `versionName 3.7`, `versionCode 12` sur les deux appareils ; « À propos » affiche 3.7 sur la tablette. |
| Tablette, Accueil paysage | Tab S6 Lite | OK après configuration des Réglages par l'utilisateur (15/12, en soirée) : classe Expanded, rail à gauche, bannière et cartes KPI à gauche, carte « Appareils » à droite avec les 4 rangées d'infrastructure, la rangée « Scan » intégrée et « Appareils suivis » en dernier ; aucun texte tronqué (`v37-tab-paysage-accueil-2`). En portrait (Medium), même carte complète sous la bannière (`v37-tab-paysage-accueil`). |
| Tablette, Statistiques paysage | Tab S6 Lite | OK : deux colonnes (trafic à gauche, disponibilité et À surveiller à droite), barres sur toute la largeur, aucun plantage, logcat propre (`v37-tab-stats`). Après redémarrage de l'agent PC sur le `main` 47ba928 : rangée agent présente (« Agent (PC) » 100,0 %, « Aucun arrêt sur 6 j mesurés », `v37-tab-stats-agent`) — libellé « Agent (PC) » venant de l'agent, contre « Agent sur le PC » sur l'Accueil (écart cosmétique mineur constaté, non corrigé). |
| Agent PC redémarré | PC | OK le 15/12 au soir : `agent/` du checkout principal restauré depuis `origin/main` (47ba928) sans toucher aux fichiers locaux hors `agent/`, service `ReseauAgent` redémarré ; base migrée en schéma v5, `agent_status` = ok avec dernier succès renseigné, aucune erreur `ProgrammingError`/`AttributeError` dans les journaux. |
| Tablette, verrouillage pendant les tests | Tab S6 Lite | Réglé à la demande de l'utilisateur : `svc power stayon true`, `screen_off_timeout` au maximum, `lockscreen.disabled=1` — la tablette reste déverrouillée pendant les tests. Rotation automatique restaurée après les captures. |
| Logcat | S25 | Aucune erreur `AndroidRuntime:E` pendant le parcours. |

## V3.6 — Galaxy S25 (déploiement du 14/12/2026, version 3.6 / code 9)

Parcours ciblé sur les changements, clair puis sombre. Captures dans `ui-captures/` (non commitées).

| Écran | Clair | Sombre |
| --- | --- | --- |
| Accueil | À vérifier avec VAO-53 : bannière « Tout est en ligne » et « 3 composants · mis à jour à HH:MM » malgré 2 appareils Tapo hors ligne ; section unique « Appareils » avec 4 lignes d'infrastructure puis « Appareils suivis » et ligne « Réseau » séparée (`v36-clair-accueil`, `v36-clair-accueil-bas`) | À vérifier avec VAO-53 : mêmes libellés et ordre, thème sombre (`v36-sombre-accueil`) |
| Appareils suivis | OK : titre, recherche, puces « Toutes » / « Indisponibles · 0 », état vide « Aucun appareil suivi » ; la liste est vide car l'agent en place n'envoie pas encore de composants `ha:` / `meross:` (`v36-clair-appareils`) | non refait |
| Réseau | OK : écran dédié, pas d'onglet supplémentaire ; état d'erreur explicite « Inventaire réseau indisponible » + « Réessayer » car l'agent en place n'expose pas encore `/network` (`v36-clair-reseau`) | non refait |
| Statistiques | OK : bandes des 4 composants d'infrastructure ; le groupe replié « Appareils » n'apparaît pas tant que l'agent n'envoie pas de composants suivis (`v36-clair-statistiques`) | OK (`v36-sombre-statistiques`) |
| Retour système | OK : Appareils puis Accueil, Réseau puis Accueil, sans plantage | OK |
| Logcat | Aucune erreur `AndroidRuntime` | Aucune erreur `AndroidRuntime` |

Limite connue (implémentée par VAO-53) : le niveau global et le décompte de la bannière ignorent volontairement Tapo, Meross, les appareils HA suivis et l'inventaire réseau ; le calcul ne lit que les 3 composants (Freebox, Home Assistant, Agent sur le PC). Les écrans « Appareils suivis » et « Réseau » sont fonctionnels mais vides ou en erreur tant que l'agent Python V3.6 n'est pas installé sur le PC.

Pas d'émulateur sur le PC de développement : les contrôles visuels sont à faire par l'utilisateur, par rapport aux planches de la maquette.

## V3-3 : icône B

- [ ] Écran d'accueil : icône en carré arrondi (ou la forme du lanceur), dégradé turquoise vers bleu, ondes discrètes en haut à droite, façade grise avec bande rouge, pastille Wi-Fi blanche en haut à droite, ombre sous la maison. Rien n'est rogné.
- [ ] Lanceur en masque rond : la maison et la pastille restent entières (si un coin de l'ombre ou de la maison est rogné, réduire l'échelle du groupe extérieur dans `ic_launcher_foreground.xml`).
- [ ] Icônes thématiques (Android 13+, Réglages, Fond d'écran et style) : silhouette de la maison avec la pastille Wi-Fi, une seule couleur.
- [ ] Nom sous l'icône : « Réseau maison ». Version de l'application : 3.0 (3).

Contrôles communs à tous les écrans, à faire en clair puis en sombre (Réglages > Apparence, ou le thème du téléphone en mode Système), sur un écran de 390 dp de large. Chaque section ci-dessous se compare à la planche correspondante de la maquette ; le mode sombre n'est pas dans la maquette, il suit les jetons du thème.

## Accueil

- [ ] Clair puis sombre : barre du haut « VaoHome » avec Actualiser et Plus d'options (Réglages dans le menu) ; bannière d'état avec pastille VPN ; deux cartes (disponibilité de la box sur 30 jours, débit moyen sur 7 jours) ; liste « Composants » ; barre du bas de 80 dp, onglet Accueil actif.
- [ ] Textes lisibles (contraste) sur fond clair comme sombre ; rien n'est rogné derrière la barre de statut ni la barre de navigation.
- [ ] Écart connu : bannière « Données périmées » quand le dernier contrôle date de plus de 5 min ; elle n'est pas dans la maquette.
- [ ] Écart connu : le sous-titre de la bannière et le texte de la pastille VPN utilisent `onOkContainer` (maquette #194D2B) ; les sous-titres des cartes de valeur utilisent `onSurfaceVariant` (maquette #5F6368).
- [ ] Accueil, agent injoignable sans données en cache : les quatre composants s'affichent avec « Inconnu » et « — » ; jeton refusé : bouton « Ouvrir les réglages ».
- [ ] Écart connu : jeton `warning` (alerte) absent de la maquette ; teinte choisie pour la lisibilité dans chaque thème.

## Statistiques

- [ ] Clair puis sombre : sélecteur de période (coche sur le choix actif), carte de vitesse avec courbe, Moyenne / Minimum / Maximum, bande « Disponibilité, jour par jour ».
- [ ] Écart connu : dates de l'axe au format « 12 oct. » (la maquette les montre de la même façon, mais les dates réelles changent chaque jour).

## Entités

- [ ] Clair puis sombre : recherche, puces de filtre (Toutes, Indisponibles), groupes par type avec compteur, lignes de 64 dp avec la disponibilité en pourcentage sur « 60 jours » (sans bande).
- [ ] Écart connu : puces de type limitées aux 4 premiers types, plus « Autres ».

## Détail

- [ ] Clair puis sombre : barre avec flèche Retour, carte de disponibilité sur 60 jours, « Dernières coupures » (Voir tout / Réduire), attributs.
- [ ] Écart connu : la raison de fin de coupure s'affiche après la durée (« revenue », « agent arrêté pendant la coupure », « entité supprimée »).
- [ ] Statistiques absentes (agent injoignable, plus ancien ou sans /stats) : à la place des cartes de disponibilité et de coupures, une carte « Statistiques indisponibles » avec un bouton « Réessayer » qui relance le chargement. Jeton refusé (401) : « Jeton refusé : vérifiez le jeton dans les réglages » avec un bouton « Ouvrir les réglages ».

## Réglages

(Écran absent de la maquette : il suit les composants communs.)

- [ ] Clair puis sombre : barre « Réglages » avec flèche Retour, pas de barre du bas ; blocs dans l'ordre Apparence, Connexion à l'agent, À propos.
- [ ] Apparence : carte « Thème » avec icône lune et la valeur actuelle en sous-titre ; sélecteur Système / Clair / Sombre, coche sur le choix actif ; un appui change le thème tout de suite et le choix survit à un redémarrage de l'application.
- [ ] Connexion à l'agent : une adresse invalide affiche l'erreur ; l'adresse d'exemple est 192.0.2.10 ; le jeton est masqué ; Enregistrer ramène à l'écran d'origine.
- [ ] À propos : « Version 3.0 ».
- [ ] Premier lancement (données de l'application effacées) : Réglages s'ouvre sans flèche Retour et le geste Retour quitte l'application sans mener à l'Accueil.

## Icône

- [ ] Voir « V3-3 : icône B » en haut de ce fichier (lanceur, masque rond, icône thématique, nom, version).

## Test complet sur le Galaxy S25 — 11 décembre 2026

APK 3.0 (versionCode 3) construit depuis `feat/app-v3` (58ecca2), tests unitaires verts, installé par ADB. Thème de l'application sur « Système », thème du téléphone forcé par `cmd uimode`. **Passe claire faite ; passe sombre interrompue à la demande de l'utilisateur** (seul l'écran Réglages et l'Accueil ont été vus en sombre, via le choix « Sombre » de l'application). Captures dans `ui-captures/` (non versionné). Aucune erreur `AndroidRuntime` pendant la passe.

Données réelles au moment du test : un appareil Tapo hors ligne (bannière rouge « 1 composant indisponible »), historique des statistiques commencé le 10 décembre vers 20 h 50 (les graphiques n'ont donc que deux jours de mesures).

| Écran | Clair | Sombre |
| --- | --- | --- |
| 1. Accueil | OK : titre, Actualiser, Plus d'options, bannière avec pastille VPN, deux cartes, carte de 4 composants ; Actualiser fait passer l'heure de 01:27 à 01:28 (`clair-accueil`, `clair-accueil-bas`) | OK au premier coup d'œil (`clair-relance-sombre-conserve`, thème « Sombre » de l'application) ; passe complète non faite |
| 2. Menu Plus d'options | OK : « Réglages » (`clair-menu`) | non testé |
| 3. Réglages | OK : retour, Apparence avec coche, jeton masqué, version 3.0 ; Sombre / Clair / Système appliqués aussitôt ; choix conservé après relance (`clair-reglages`, `clair-reglages-choix-sombre`, `clair-reglages-choix-clair`, `clair-reglages-systeme`) | OK (`clair-reglages-choix-sombre`) |
| 4. Statistiques | OK : 60 jours par défaut avec coche, 7 et 30 jours rechargent les cartes, rien sous la barre du bas (`clair-stats`, `clair-stats-7j`, `clair-stats-bas`). Remarque : l'échelle du graphique (moyennes par jour, « 20 Mb/s ») et le « Maximum » (mesure brute, 235 Mb/s) ne parlent pas de la même chose | non testé |
| 5. Entités | **Écart E2** : changer de puce garde la position de défilement, la liste s'ouvre au milieu sans en-tête de groupe. **Écart E3** : en-têtes `ai_task · 1`, `alarm_control_panel · 1` non traduits. **Écart E4** : des entités à l'état `unknown` (boutons de caméra, tâche IA) sont affichées « Indisponible depuis 19 h 09 » en rouge, comptées dans « Indisponibles · 165 », avec 100,0 % de disponibilité. Recherche et puces filtrent correctement (`clair-entites`, `clair-entites-recherche`, `clair-entites-indispo2`). Remarque : pas de bouton pour effacer la recherche | non testé |
| 6. Détail | OK : pas de barre du bas, flèche Retour, bannière avec identifiant, 60 barres, Dernières coupures, Attributs dans l'ordre Nom / Type / Dernier changement (`clair-detail`, `clair-detail-bas`). **Écart E3** : Type « alarm_control_panel (alarm_control_panel) ». **Écart E1** : au retour, la liste revient en haut au lieu de la position quittée (vu deux fois) | non testé |
| 7. Barre de navigation | OK : onglets dans les deux sens, pastille sur l'onglet actif, Retour depuis Statistiques ramène à l'Accueil sans plantage (`clair-nav`) | non testé |
| 8. Icône | OK : icône B, nom « Réseau maison » (`clair-icone`) | — |
| 9. États d'erreur | non testé (VPN et agent joignables) | non testé |

### Analyse des écarts

- **E1, position perdue au retour du Détail.** `EntitiesScreen` crée l'état de sa `LazyColumn` lui-même ; quand le Détail s'affiche, l'écran quitte la composition et l'état est perdu.
- **E2, position gardée au changement de filtre.** Le même état de liste est réutilisé quand la puce ou la recherche change ; rien ne ramène la liste en haut.
- **E3, types non traduits.** `DOMAIN_LABELS` et `TYPE_LABELS` (`EntityModel.kt`) ne couvrent que 8 domaines ; pour un domaine inconnu, `typeLabel` répète le domaine deux fois. Les groupes sont triés par nom technique, pas par libellé affiché.
- **E4, `unknown` traité comme une panne.** `isUnavailable` compte l'état `unknown`, alors que le modèle de données dit « Une entité est en coupure quand son état est « unavailable ». L'état « unknown » n'en est pas une. » L'agent est donc cohérent (pas de coupure, 100 %) et c'est l'application qui se contredit. Dans Home Assistant, `unknown` est l'état normal d'un bouton jamais pressé ou d'une tâche IA.
- **Non retenu comme écart :** dans le Détail de « Gateway Cuisine », la bannière dit « depuis hier 06:21 » (dernier changement selon Home Assistant) et la coupure « Hier, depuis 20:49 » (début de l'historique de l'agent). Cette différence ne concerne que les entités déjà en panne quand l'historique a commencé ; elle disparaît pour les coupures suivantes.

Corrections prévues dans `doc/superpowers/plan/app-v3.1.md`.

## Vérification V3.1 sur le Galaxy S25 — 11 décembre 2026

APK 3.1 (versionCode 4) de `feat/app-v3.1` (515add1), 104 tests unitaires verts. **Périmètre réduit à la demande de l'utilisateur : écran Entités (et Détail ouvert depuis la liste), thème clair seulement.** Le reste du test complet n'a pas été refait. Thème du téléphone remis sur `auto` à la fin. Aucune erreur `AndroidRuntime`.

Durée de développement : environ 8 min pour l'agent développeur (V3.1-1 à V3.1-4), pour une estimation de 25 à 40 min.

| Écran | Clair | Sombre |
| --- | --- | --- |
| Entités, E4 (`unknown`) | OK : lignes « Inconnu » en pastille bleue, « Indisponibles » passe de 165 à 90 (`v31-clair-entites`) | non testé (hors périmètre) |
| Entités, E3 (libellés) | OK : tous les en-têtes vus sont en français (« Alarmes », « Assistants vocaux », « Boutons », « Caméras », « Événements » … « Tâches IA », « Télécommandes », « Zones ») et rangés par libellé, accents ignorés (`v31-clair-entites`, `v31-clair-entites-fin`) | non testé |
| Entités, E1 (retour du Détail) | OK : même première ligne avant et après (`v31-clair-entites-retour`) ; idem avec une recherche active, recherche conservée (`v31-clair-entites-recherche-retour`) | non testé |
| Entités, E2 (changement de puce) | OK : « Indisponibles » puis « Toutes » repartent sur l'en-tête « Alarmes · 1 » (`v31-clair-entites-indispo`) | non testé |
| Entités, retour sur l'onglet | OK : liste en haut. Remarque : la recherche saisie reste active (comportement de la V3.0, non demandé par le plan) | non testé |
| Détail | OK : entité `unknown`, bannière verte « Inconnu », Type « Bouton (button) » (`v31-clair-detail`) ; Type « Alarme (alarm_control_panel) » pour Gateway Cuisine | non testé |

## V3.2 : test complet sur le Galaxy S25 (2026-12-11, thème clair seulement)

APK `feat/app-v3.2` (3.2, versionCode 5), agent du PC en version `main` (sans V3.2-5 : panneau Tapo « Détail non fourni par l'agent », attendu). Thème sombre non testé à la demande de l'utilisateur (seule la bascule Sombre / Clair / Système des Réglages a été vérifiée). Aucun plantage (`logcat AndroidRuntime:E` vide). Captures `clair-*` dans `android/ui-captures/` (non versionné).

| Écran | Clair | Sombre |
| --- | --- | --- |
| Accueil | OK : bannière « Appareils Tapo : 2 hors ligne », « 4 composants · mis à jour à HH:MM », pastille « Réseau local », chevrons, Actualiser change l'heure. **Écarts** : G1 sous-titres et noms tronqués (« Ligne 1 Gb/s · tr… », « 535 entités suivi… », « Appareils T… ») ; G2 pastille « Réseau local » avec l'icône cadenas du VPN (`clair-accueil`, `clair-accueil-bas`) | non testé |
| Panneau Tapo | OK : s'ouvre depuis la ligne, « Détail non fourni par l'agent · 2 sur 4 en ligne » (`clair-panneau-tapo`) | non testé |
| Menu | OK : « Réglages » (`clair-menu`) | non testé |
| Réglages | OK : Apparence (bascule immédiate, choix conservé après relance), Ma box (choix conservé), Tester la connexion → « Agent joint, jeton accepté », version 3.2. **Écart** G13 : icône Wi-Fi (celle de Tapo) pour l'offre Freebox ; la liste de 6 offres repousse « Connexion à l'agent » sous le pli (`clair-reglages`, `clair-reglages-bas`, `clair-reglages-relance`) | non testé |
| Statistiques | OK : sélecteur 7 / 30 / 60, Débit de la ligne, comparaison « 1 Gb/s sur 8 Gb/s annoncés », notes d'arrêt, panneau d'un jour, carte « À surveiller », « Voir tout » → Entités sur « Indisponibles ». **Écarts** : G3 courbe illisible quand 1 à 2 jours sont mesurés (trait collé à droite) ; G4 « mesuré sur 1 j sur 60 » alors que la bande montre 2 jours mesurés ; G5 « 0,0 % » avec « ≈ 13 h 15 d'arrêt sur 60 jours » (l'arrêt est rapporté à 60 jours au lieu des jours mesurés) ; G6 légende « ▮ ▄ ▁ » en couleur de texte, ni la forme ni la couleur des barres ; G7 sous-titres « 2 coupures · la plus longue :… » tronqués ; G8 retour du Détail : Statistiques revient en haut au lieu de la carte « À surveiller » ; G10 « la plus longue : 7 h 06 » (À surveiller) contre « 7 h 44 » (Détail) pour Gateway Cuisine (`clair-stats-1` à `-4`, `clair-panneau-jour`, `clair-stats-7j`) | non testé |
| Entités | OK : puces, filtre, recherche et bouton « Effacer la recherche », position conservée au retour du Détail. **Écarts** : G12 après « Effacer la recherche », le clavier reste ouvert ; G15 homonymes indiscernables (deux « Pan left », deux « Tilt down ») (`clair-entites-indispo`, `clair-entites-recherche`) | non testé |
| Détail | OK : bannière, 60 barres, note de couverture, Dernières coupures, Attributs. **Écarts** : G9 bannière « Indisponible depuis 06:41 » et liste « depuis 1 h 02 » contre « Aujourd'hui, depuis 07:37 · En cours » dans Dernières coupures (07:37 = redémarrage de l'agent) ; G7 « agent arrêté pendant la coup… » tronqué ; G11 Tilt down (salon) 95,2 % dans la liste, 94,8 % dans le Détail ; G14 attributs bruts « restored », « supported_features » (`clair-detail`, `clair-detail-bas`, `clair-detail-depuis-stats`) | non testé |
| Navigation | OK : onglets dans les deux sens, retour système depuis un onglet revient à l'Accueil, sans plantage (`clair-nav`) | non testé |
| Icône | non vérifiée : l'icône n'est pas sur la première page de l'écran d'accueil | non testé |

### Revérification des corrections V3.2-17 à 22 (2026-12-11, thème clair)

APK avec les corrections (`7709831`), agent du PC toujours en version `main` (corrections G9 et G10 non installées). Aucun plantage. Captures `v2-clair-*`.

| Écart | Résultat |
| --- | --- |
| G1 lignes de l'Accueil | OK : noms et sous-titres entiers, sur 2 lignes si besoin (`v2-clair-accueil-bas`) |
| G2 pastille Réseau local | OK : icône maison |
| G3 courbe | OK : « Courbe affichée à partir de 7 jours mesurés (2 j pour l'instant) » (`v2-clair-stats-1`) |
| G4 couverture | OK : « mesuré sur 2 j sur 60 », conforme à la bande |
| G5 temps d'arrêt | OK : « ≈ 13 min d'arrêt sur 2 j mesurés » |
| G6 légende | OK : barres dessinées vertes, rouges et grises (`v2-clair-stats-3`) |
| G7 textes coupés | OK : 2 lignes dans À surveiller et Dernières coupures |
| G8 retour du Détail vers Statistiques | OK à peu près : la carte À surveiller reste visible, avec un décalage d'environ 80 dp vers le haut (`v2-clair-stats-retour`) |
| G9 début de la coupure en cours | à revoir après la réinstallation de l'agent : le Détail affiche encore « depuis 07:37 » (coupure enregistrée avant la correction) |
| G10 plus longue coupure | à revoir après la réinstallation de l'agent : encore 7 h 06 contre 7 h 44 |
| G11 | voulu, documenté dans la spec |
| G12 clavier | OK : fermé après « Effacer la recherche » |
| G13 offre Freebox | OK : une ligne qui ouvre un panneau ; « Connexion à l'agent » visible sans défiler (`v2-clair-reglages-offre`) |
| G14 attributs | OK : « Autres attributs » regroupe `restored` et `supported_features` (`v2-clair-detail-attributs`) |
| G15 homonymes | OK : « ipcam_garage_c211_pan_left · … » et « ipcam_salon_c211_pan_left · … » (`v2-clair-entites`) |

## V3.3 : test sur le Galaxy S25 et la Galaxy Tab S6 Lite (2026-12-11, VAO-5)

APK 3.3 (versionCode 6) installé sur les deux appareils, application sur « Système », thème forcé par `cmd uimode night no/yes`, remis à `auto` à la fin sur chaque appareil. Tablette : 2000 × 1200 px à 280 dpi, soit 1 143 dp de large en paysage (classe Expanded), **taille de police système 1,3 et police en gras** (réglages One UI de l'utilisateur ; le S25 est à 1,0). Rotation de la tablette forcée en paysage pendant le test, puis remise à l'état d'origine (rotation automatique activée, `user_rotation` 0). Agent joint sur les deux appareils (« Agent joint, jeton accepté »). `logcat AndroidRuntime:E` vide sur les deux appareils. Captures dans `ui-captures/` (non commitées) ; celles des Réglages montrent l'adresse de l'agent et ne doivent jamais être jointes.

| Écran | Appareil | Clair | Sombre |
| --- | --- | --- | --- |
| Accueil | S25 | OK, mise en page V3.2 (barre du bas, une colonne), « Actualiser » met l'heure à jour (`s25-clair-accueil`, `-accueil-bas`) | OK (`s25-sombre-accueil`, `-accueil-bas`) |
| Menu | S25 | OK, « Réglages » (`s25-clair-menu`) | OK (`s25-sombre-menu`) |
| Réglages | S25 | OK : Système / Clair / Sombre appliqués aussitôt, choix « Sombre » conservé après relance, offre dans un panneau, « Tester la connexion » → « Agent joint, jeton accepté », À propos 3.3 (`s25-clair-reglages`, `-reglages-bas`, `s25-reglages-choix-sombre`, `-choix-clair`, `s25-relance-sombre-conserve`, `s25-clair-panneau-offre`) | OK (`s25-sombre-reglages`, `s25-sombre-panneau-offre`) |
| Statistiques | S25 | OK : 7 / 30 / 60 jours, panneau d'un jour, À surveiller → Détail → retour, « Voir tout » → Entités sur « Indisponibles ». Écart connu G8 (retour décalé d'environ 80 dp) inchangé (`s25-clair-stats-1` à `-4`, `-stats-7j`, `-stats-30j`, `-panneau-jour`, `-stats-retour`) | OK (`s25-sombre-stats-1` à `-3`) |
| Entités | S25 | OK : recherche, « Effacer la recherche », puces, position conservée au retour du Détail (`s25-clair-entites-indispo`, `-entites-recherche`, `-entites`, `-entites-retour`) | OK (`s25-sombre-entites`, `-entites-indispo`) |
| Détail | S25 | OK, plein écran avec flèche « Retour ». Écarts connus G9 et G10 (côté agent, pas encore réinstallé) (`s25-clair-detail-depuis-stats`, `-detail-bas`) | OK (`s25-sombre-detail`, `-detail-depuis-stats`) |
| Navigation | S25 | OK, retour système depuis un onglet → Accueil, sans plantage (`s25-clair-nav`) | OK |
| Rail | Tablette | **Écart** : rail à gauche, pastille sur l'onglet actif, dans les marges système, pas de barre du bas, mais le libellé « Statistiques » est coupé au milieu du mot (« Statistiqu / es ») avec la police 1,3 (toutes les captures `tab-*`) | Même écart |
| Accueil | Tablette | OK : deux colonnes (bannière et deux cartes à gauche, Composants à droite), « Actualiser » (`tab-clair-accueil`) | OK (`tab-sombre-accueil`), panneau Tapo à 640 dp (`tab-sombre-panneau-tapo`) |
| Menu | Tablette | OK (`tab-clair-menu`) | OK (`tab-sombre-menu`) |
| Réglages | Tablette | OK : centré (environ 570 dp), thème appliqué aussitôt, « Agent joint, jeton accepté », À propos 3.3, panneau de l'offre à 640 dp (`tab-clair-reglages`, `-reglages-bas`, `tab-reglages-choix-sombre`, `-choix-clair`, `tab-clair-panneau-offre`) | OK (`tab-sombre-reglages`, `-panneau-offre`) |
| Statistiques | Tablette | OK : sélecteur sur toute la largeur, Trafic à gauche, Disponibilité et À surveiller à droite, barres de jours sur toute la largeur de la carte, panneau d'un jour à 640 dp ; À surveiller → Détail plein écran centré sans rail, retour à Statistiques à la même position (`tab-clair-stats-1`, `-stats-7j`, `-stats-2`, `-stats-bas`, `-panneau-jour`, `-detail-depuis-stats`, `-stats-retour`). La courbe (et ses dates) n'est pas visible : 2 jours mesurés seulement | OK (`tab-sombre-stats-1`, `-panneau-jour`, `-stats-bas`, `-detail-depuis-stats`, `-stats-retour`) |
| Entités | Tablette | OK : liste à gauche, « Choisis une entité » à droite, ligne touchée → détail à droite sans flèche « Retour », ligne sur fond `primaryContainer` lisible, 1er retour ferme le détail, 2e retour → Accueil (`tab-clair-entites-indispo`, `-entites-detail`, `-entites-detail-bas`, `-entites-apres-retour`, `-entites-recherche`). Remarque : dans la liste de 380 dp avec la police 1,3, « Indisponible depuis 5… » est tronqué | OK, ligne choisie lisible en sombre (`tab-sombre-entites-indispo`, `-entites-detail`) |
| Rotation | Tablette | OK : paysage → portrait (Détail plein écran de la même entité) → paysage (deux panneaux, même entité), sans plantage (`tab-clair-rotation-portrait`, `-rotation-paysage`). Une fois, juste après la rotation, le premier retour n'a pas fermé le détail ; non reproduit à l'essai suivant | non refait |
| Navigation | Tablette | OK (`tab-clair-nav`) | OK |

Remarques : en portrait (classe Medium), la colonne « supported_features » des attributs se coupe au milieu du mot avec la police 1,3 (`tab-clair-rotation-portrait`). Pendant le test, la tablette a plusieurs fois repris la rotation automatique ou l'écran de veille (photos) : les captures prises en portrait par erreur sont suffixées `-portrait-imprevu` et ne comptent pas.
