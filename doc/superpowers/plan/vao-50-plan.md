# Plan d'exécution — VAO-50 « Composants Meross »

> Source : VAO-50 (Linear, Todo), décision utilisateur du 12/12/2026.
> Prérequis de VAO-52 et VAO-51 : à exécuter en premier, jamais en parallèle.
> Maquette : `doc/superpowers/maquettes/V3.6_maquette_reseau_et_appareils.html`.
> Spécification : `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.6 ».
> Modèle de données : `doc/superpowers/specs/statistiques-modele-de-donnees.md`, section « Changements de la V3.6 ».

## 1. Décisions déjà prises

| Sujet | Décision |
| --- | --- |
| Source | appareils Meross déjà exposés dans Home Assistant, aucun connecteur direct (ni API locale, ni cloud) |
| Granularité | un composant par appareil Meross |
| Clé | `meross:<entity_id>` |
| Historique | disponibilité 30/60 jours, coupures et bandes jour par jour dans les cartes existantes |
| Fermeture de coupure | motif `device_removed` quand l'appareil quitte le registre Home Assistant |
| Bannière d'Accueil | hors décompte : depuis V3.6 elle ne compte que Freebox, Home Assistant et Agent sur le PC |
| Alertes | aucune dans ce ticket |
| Dépendances | aucune nouvelle, lecture seule |

## 2. Modèle et règles

- Le composant dérive des entités Home Assistant déjà lues par l'agent : aucun secret, aucun appel réseau supplémentaire vers Meross.
- `label` = nom lisible de l'appareil ; `detail` = état court ; `metrics_json` = nombre d'entités suivies et nombre d'entités indisponibles.
- Les lignes Meross ne rejoignent pas le décompte de la bannière ; elles restent visibles dans la section « Appareils » de l'Accueil, repliées dans la ligne « Appareils suivis » une fois VAO-52 livré.
- Migration de `user_version` 2 à 3 : `component_outages.end_reason` accepte `device_removed`. Aucune table nouvelle.
- `/status` et `/stats/components` portent les composants `meross:` en plus des composants existants ; aucune route nouvelle.

## 3. Tâches (une tâche = un commit, tests d'abord pour la logique pure)

### Agent Python

1. **VAO-50 : repérer les appareils Meross dans Home Assistant** — `collectors/home_assistant.py`
   lecture du registre appareils et des entités, sélection déterministe des entités Meross. Tests avec deux entités d'un même appareil et un appareil sans entité suivie.
2. **VAO-50 : composer un composant par appareil** — `collectors/home_assistant.py`, `models.py`
   code `meross:<entity_id>`, libellé, métriques, règle `ok`. Tests avec un appareil disponible, un indisponible et un retiré.
3. **VAO-50 : ajouter `device_removed` à la migration v3** — `schema.py`, `store.py`
   contrainte `end_reason` étendue, clôture de la coupure d'un appareil retiré. Tests de migration v2 → v3, ouverture puis fermeture sur retrait.
4. **VAO-50 : exposer les composants dans `/status` et `/stats/components`** — `api.py`, `main.py`
   aucun champ secret, aucune adresse IP. Tests de contrat sur les réponses.

### Application Android

5. **VAO-50 : filtrer les composants Meross** — `MainViewModel.kt`, `ui/HomeScreen.kt`
   hors décompte de la bannière ; visibles dans la section « Appareils » ou repliés dans la synthèse VAO-52. Tests unitaires du filtrage.
6. **VAO-50 : textes et accessibilité** — `res/values/strings.xml`
   libellés et descriptions, aucune couleur écrite en dur.

### Documentation

7. **VAO-50 : spec, plan et modèle de données** — `doc/superpowers/`
   sections « Changements de la V3.6 » en UTF-8 avec accents.

## 4. Critères d'acceptation

- [ ] Un appareil Meross déjà dans Home Assistant donne un composant `meross:<entity_id>`, sans connecteur direct.
- [ ] Son historique alimente les cartes de disponibilité existantes ; `device_removed` clôt proprement une coupure.
- [ ] La bannière d'Accueil reste à 3 composants : Freebox, Home Assistant, Agent sur le PC.
- [ ] Aucune nouvelle dépendance ; application en lecture seule.
- [ ] `testDebugUnitTest` vert ; un seul build par commit.

## 5. Ordre

**VAO-50 → VAO-52 → VAO-51**. VAO-51 et VAO-52 ne sont jamais développés en parallèle.
