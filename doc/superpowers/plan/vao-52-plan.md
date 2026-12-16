# Plan d'exécution — VAO-52 « Statut par appareil »

> Source : VAO-52 (Linear, Backlog → à-valider), analyse BA, brainstorming du 14/12/2026.
> Maquette : `doc/superpowers/maquettes/V3.6_maquette_reseau_et_appareils.html`, écrans 1, 2, 5 et 6.
> **Dépend de VAO-50** (schéma v3, motif `device_removed`, mécanisme « un composant par appareil »).
> Doit passer **avant** VAO-51 (schéma v4) et jamais en même temps.
> À exécuter dans un worktree du dépôt `reseau-maison-opencode` (`.worktrees/vao-52`), branche fournie par Linear.

## 1. Décisions déjà prises (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Domaines suivis | `media_player`, `camera`, `cover`, `climate`, `vacuum`, `alarm_control_panel`, `lock`, `fan` |
| Exclus | `device_tracker`, `sensor`, `binary_sensor`, `switch`, `light` |
| Source | appareils de Home Assistant uniquement, aucun connecteur local |
| Clé | `device_id` du registre HA, code composant `ha:<device_id>` |
| État | **entité principale** par domaine, repli « en ligne si au moins une entité répond » |
| Anti-clignotement | deux cycles de confirmation avant d'ouvrir une coupure |
| Accueil | une seule section « Appareils » : les quatre lignes d'infrastructure puis la ligne « Appareils suivis » (N en ligne · K hors ligne) ouvrant la liste groupée ; la section Meross de VAO-50 y est repliée ; pas de bloc « Composants » séparé |
| Statistiques | groupe « Appareils · N · X % » replié par défaut, pires d'abord |
| Bannière | décompte et niveau global limités à Freebox, Home Assistant et Agent sur le PC (3 composants) ; Tapo, Meross et les appareils suivis hors décompte |
| Alertes | aucune pour ce ticket |

## 2. Modèle et règles

- Liste blanche des domaines **côté agent** (`device_domains` dans le code, pas de réglage dans l'app,
  aucun secret). Une entrée par domaine, ordre de priorité = celui du tableau ci-dessus.
- Pour chaque appareil HA ayant au moins une entité suivie :
  - `primary` = première entité dont le domaine est dans la liste (ordre alphabétique du `entity_id`
    à domaine égal, pour être déterministe) ;
  - `state` = `on` si l'entité principale est disponible ; si elle manque au registre, repli
    « au moins une entité de l'appareil disponible » ;
  - `off`/`not_home` comptent comme **en ligne** : seul `unavailable`/`unknown` prolongé compte comme panne.
- Anti-clignotement : compteur en mémoire par appareil ; la coupure ne s'ouvre qu'au **deuxième cycle
  consécutif** indisponible, et se ferme dès le premier cycle disponible (pas de délai à la fermeture).
- Composant `ha:<device_id>` : `label` = nom d'appareil (`name_by_user`, sinon `name`), `detail` =
  nombre d'entités indisponibles, `metrics` = `{ "entities": n, "unavailable": k }`.
- Historique : `components` / `current_status` / `component_outages` existants, aucune table nouvelle.
  `device_removed` (livré par VAO-50) clôt la coupure d'un appareil qui quitte le registre.
- Aucun doublon dans la liste des composants : un appareil qui n'a aucune entité suivie n'existe pas.

## 3. Contrat d'API (aucune route nouvelle)

- `/status` : les composants `ha:<device_id>` apparaissent à côté des quatre composants d'infrastructure.
- `/stats/components` : une entrée par appareil, bandes jour par jour, mêmes champs que les composants.
- L'application filtre et regroupe par préfixe `ha:` ; les quatre composants d'infrastructure restent
  traités comme aujourd'hui.

## 4. Tâches (une tâche = un commit, tests d'abord pour la logique pure)

### Agent Python

1. **VAO-52 : choisit l'entité principale d'un appareil** — `devices.py` (ou module voisin)
   liste blanche des domaines, sélection déterministe, repli « au moins une entité disponible ».
   Tests unitaires des trois cas (domaine prioritaire présent, absent, appareil sans entité suivie).
2. **VAO-52 : compose un composant par appareil** — `collectors/home_assistant.py`, `models.py`
   regroupement entité → appareil via le cache existant, code `ha:<device_id>`, libellé, métriques,
   `ok` calculé par la règle ci-dessus. Tests avec un appareil à plusieurs entités et un appareil muet.
3. **VAO-52 : confirme avant de déclarer hors ligne** — `main.py`, `store.py`
   compteur en mémoire (deux cycles), ouverture de coupure au second, fermeture immédiate au retour,
   remise à zéro au redémarrage (une coupure s'ouvre alors au cycle suivant, comportement accepté).
   Tests : un cycle indisponible = rien, deux = coupure, retour = fermeture.
4. **VAO-52 : clôt une coupure sur appareil retiré** — `store.py`
   réutilise `device_removed` de VAO-50, vérifie qu'un appareil retiré ne reste pas « en panne »
   et ne réapparaît pas dans les stats. Tests de retrait puis retour.

### Application Android

5. **VAO-52 : modèle « appareils »** — `DeviceModel.kt` (ou extension de `EntityModel.kt`)
   dérivation depuis les composants `ha:`, regroupement par catégorie, compteurs en ligne/hors ligne,
   tri « pires d'abord ». Tests unitaires purs (aucune dépendance Android).
6. **VAO-52 : section « Appareils » fusionnée sur l'Accueil** — `ui/HomeScreen.kt`, `MainViewModel.kt`
   renomme la section « Composants » en « Appareils », garde les quatre lignes d'infrastructure
   dans la même carte et ajoute la ligne « Appareils suivis » (N en ligne · K hors ligne),
   pastille rouge si K > 0, chevron, ouverture de l'écran ; repli de la section Meross de VAO-50
   dans cette ligne. Aucun bloc séparé, aucune liste de N appareils sur l'Accueil.
   La bannière ignore Tapo et les appareils suivis : elle ne lit que `freebox`, `home_assistant` et `agent` (implémenté par VAO-53).
7. **VAO-52 : écran Appareils** — `ui/DevicesScreen.kt`, `MainNav.kt`
   groupes par catégorie avec « · N · X % », lignes de 68, état en clair (« hors ligne depuis 2 h 14 »),
   pourcentage au-dessus de « 60 jours », puces (Tous, Hors ligne, puis catégories), états vide et erreur.
8. **VAO-52 : groupe replié dans Statistiques** — `ui/StatsScreen.kt`
   en-tête « Appareils · N · X % » replié par défaut, dépliage d'un geste, pires d'abord,
   quatre composants d'infrastructure toujours en tête, retour à la même position.
9. **VAO-52 : tablette** — `ui/DevicesScreen.kt`, `ui/AdaptiveLayout.kt`
   liste à gauche, détail de l'appareil à droite, ligne choisie en surbrillance, retour qui ferme le détail.
10. **VAO-52 : textes et accessibilité** — `res/values/strings.xml`
    libellés, descriptions ; état jamais porté par la couleur seule (déjà exigé par un ticket ouvert).

### Documentation

11. **VAO-52 : spec, plan et modèles** — `doc/superpowers/specs/app-v3-design.md`,
    `doc/superpowers/plan/app-v3.6.md`, `doc/superpowers/specs/statistiques-modele-de-donnees.md`,
    section « Changements de la V3.6 ». UTF-8 avec accents.

## 5. Critères d'acceptation

- [ ] Une Sonos qui perd un capteur reste **en ligne** (règle de l'entité principale).
- [ ] Un appareil indisponible un seul cycle ne crée aucune coupure ; deux cycles en créent une.
- [ ] Le retour d'un appareil ferme sa coupure immédiatement.
- [ ] Un appareil retiré de Home Assistant ne reste pas « en panne » à vie (`device_removed`).
- [ ] L'Accueil n'a **qu'une** section « Appareils » : quatre lignes d'infrastructure puis une seule ligne « Appareils suivis », jamais N lignes d'appareils.
- [ ] Statistiques : groupe replié par défaut, les quatre composants d'infrastructure restent visibles.
- [x] La bannière compte 3 composants (Freebox, Home Assistant, Agent sur le PC) : ni Tapo, ni Meross, ni les appareils suivis ne gonflent son décompte ou son niveau global.
- [ ] Aucun domaine exclu (`device_tracker`, `sensor`, `binary_sensor`, `switch`, `light`) ne devient un composant.
- [ ] Aucune nouvelle dépendance ; textes dans `strings.xml` ; application en lecture seule.
- [ ] `testDebugUnitTest` vert ; un seul build par commit.

## 6. Risques et parades

| Risque | Parade |
| --- | --- |
| Parc volumineux (25 à 35 appareils) | section « Appareils » avec une seule ligne de synthèse, groupe dans Statistiques, pires d'abord |
| Noms d'appareils en double | suffixe de désambiguïsation (« Sonos · 2 ») comme pour les entités |
| Appareil sans entité principale | repli « au moins une entité disponible » ; sinon l'appareil n'est pas suivi |
| Redémarrage de l'agent pendant une panne | coupure ouverte au cycle suivant ; pas de trou de plus d'un cycle |
| Chevauchement avec les entités | l'onglet Entités garde les entités, l'écran Appareils montre les appareils ; aucun renommage croisé |

## 7. Estimation

Agent 2,5 j · application 1 j · documentation et parcours 0,5 j → **≈ 4 jours**.
Ordre : **VAO-50** (v3) → **VAO-52** → **VAO-51** (v4).
