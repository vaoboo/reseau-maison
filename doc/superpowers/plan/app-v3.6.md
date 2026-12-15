# Plan d'exécution — V3.6 (appareils suivis et inventaire réseau)

> Tickets Linear, dans cet ordre : **VAO-50 → VAO-52 → VAO-51**. VAO-51 et VAO-52 ne sont jamais développés en parallèle : mêmes fichiers agent, deux migrations de schéma.
> Maquette : `doc/superpowers/maquettes/V3.6_maquette_reseau_et_appareils.html`.
> Spécification : `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.6 ».
> Modèle de données : `doc/superpowers/specs/statistiques-modele-de-donnees.md`, section « Changements de la V3.6 ».
> Plans détaillés par ticket : `doc/superpowers/plan/vao-50-plan.md`, `vao-51-plan.md` et `vao-52-plan.md` (copies de travail aussi dans les worktrees correspondants).

## Règles communes

- Une tâche du plan = un commit préfixé par l'identifiant du ticket ; tests d'abord pour la logique pure.
- Règles « Grandes polices » R1 à R5 de la V3.4 ; textes dans `strings.xml`, aucune couleur écrite dans un écran.
- Application en lecture seule, aucune nouvelle dépendance.
- Aucune adresse IP, aucun jeton, aucun nom d'appareil réel ni topic ntfy dans le code, les tickets, les commits ou les captures.

## VAO-50 — composants Meross dérivés de Home Assistant

1. Lire les appareils Meross du registre Home Assistant déjà historisé, sans connecteur direct.
2. Créer un composant par appareil, code `meross:<entity_id>`, dans `components` / `current_status` / `component_outages`.
3. Migration v3 (`user_version = 3`) : `component_outages.end_reason` accepte `device_removed`.
4. Tests : apparition, coupure, fermeture, retrait d'un appareil.

## VAO-52 — statut par appareil

Décision utilisateur du 14/12/2026 : sur l'Accueil, **fusionner « Composants » et « Appareils » en une seule section intitulée « Appareils »**. Le détail figure au point 4 de l'Accueil dans la spec ; la maquette et le plan du ticket sont alignés.

1. Domaines suivis : `media_player`, `camera`, `cover`, `climate`, `vacuum`, `alarm_control_panel`, `lock`, `fan`. Exclus : `device_tracker`, `sensor`, `binary_sensor`, `switch`, `light`.
2. Un composant par appareil HA, code `ha:<device_id>` ; entité principale par domaine, repli « au moins une entité répond ».
3. Anti-clignotement : deux cycles `unavailable` consécutifs ouvrent une coupure ; le retour la ferme immédiatement ; `device_removed` clôt un appareil retiré.
4. Accueil : renommer la section en « Appareils », garder les quatre lignes d'infrastructure dans la même carte et ajouter **une seule** ligne « Appareils suivis » (N en ligne · K hors ligne, pastille de compteur, chevron) qui ouvre l'écran groupé. Section Meross de VAO-50 repliée dedans. Aucun bloc séparé, jamais N lignes d'appareils.
5. Statistiques : groupe « Appareils · N · X % » replié par défaut, après les quatre composants d'infrastructure. Tablette en paysage : liste à gauche, détail à droite.
6. Bannière : décompte et niveau global limités à Freebox, Home Assistant et Agent sur le PC (**3 composants**). Appareils Tapo, Meross et les appareils suivis restent visibles dans la carte mais hors décompte ; Tapo garde sa pastille dans sa ligne. Aucune alerte dans ce ticket.

## VAO-51 — inventaire réseau

1. Clients LAN et baux DHCP Freebox, droits Réseau/DHCP activés par l'utilisateur, jeton inchangé.
2. Migration v4 (`user_version = 4`) : `network_devices` et historique via `component_outages` (`net:<mac>`).
3. Route `/network` sans adresse IP ; carte « Réseau » sur l'Accueil à part de la section « Appareils », écran plein sans cinquième onglet.
4. « Inconnu » sans nom d'hôte ; absent plus de 7 jours hors décompte, purge à 65 jours ; rapprochement MAC puis nom normalisé.
5. Alerte sur tout nouvel appareil avec nom ; MAC localement administrées exclues ; une notification par cycle, jamais deux fois la même MAC.

## VAO-53 — statut global limité aux 3 composants

1. Filtrage sur `BANNER_COMPONENT_IDS` (`freebox`, `home_assistant`, `agent`) dans `ui/HomeBanner.kt` : le décompte, le niveau, le titre, le détail et la fraîcheur de la bannière d'Accueil ne portent que sur ces 3 composants. Tapo, Meross, `ha:` et `net:` ne modifient ni le titre, ni le niveau, ni le décompte.
2. « Données périmées » calculée sur les 3 composants comptés uniquement (avant `newestCheckedAt`).
3. Retirer la branche Tapo de `singleDownTitle` (elle ne sert plus à la bannière) ; `tapoChipText` et `strings.tapoDown` restent utilisés par la ligne Appareils Tapo.
4. Aperçu « 4 composants » de `ui/Components.kt` aligné (« 3 composants »).
5. Tests : nouveau test du filtrage (échec d'abord), adaptation validée des assertions de `android/app/src/test/java/fr/maison/reseau/HomeBannerTest.kt`.

## Déploiement — version 3.6.2 (15/12/2026)

- `versionName = "3.6.2"`, `versionCode = 10` ; « À propos » affiche 3.6.2 (lu dans le paquet).
- La 3.6.2 regroupe les tickets In Review deployés ensemble sur le Galaxy S25 : VAO-4, VAO-16, VAO-17, VAO-18, VAO-27, VAO-44, VAO-45, VAO-46, VAO-50, VAO-51, VAO-52.
- `testDebugUnitTest` et `assembleDebug` verts avant installation ; aucun `pm clear`.

## Critères d'acceptation

- [x] Accueil : une seule section « Appareils », une seule ligne de synthèse pour les appareils suivis, bannière à trois composants (Freebox, Home Assistant, Agent sur le PC).
- [ ] VAO-50 avant VAO-52 avant VAO-51 ; aucun développement en parallèle de VAO-51 et VAO-52.
- [ ] Aucun domaine exclu ne devient un composant ; une Sonos qui perd un capteur reste en ligne.
- [ ] Deux cycles `unavailable` ouvrent une coupure ; le retour la ferme immédiatement ; un appareil retiré ne reste pas en panne.
- [ ] `testDebugUnitTest` vert ; un seul build par commit ; vérification S25 et tablette en clair et sombre.
