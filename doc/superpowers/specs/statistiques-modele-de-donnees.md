# Modèle de données : statistiques de disponibilité

Validé le 10 décembre 2026. Ce document décrit les tables, leurs relations et le dictionnaire de données de la base SQLite de l'agent, telle que la définit la conception « Statistiques de disponibilité : conception du stockage (v2, partie 1) ».

Documents liés, dans le dépôt : la conception du stockage (`doc/superpowers/specs/2026-12-10-statistiques-stockage-design.md`) et le plan de réalisation (`doc/superpowers/plan/2026-12-10-statistiques-stockage.md`). Ce modèle de données est enregistré sous `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md`. Ces trois documents évoluent ensemble : toute modification de l'un met les deux autres à jour.

## Conventions

- Base : SQLite, avec `PRAGMA foreign_keys = ON` à chaque connexion et `PRAGMA user_version = 2` pour le schéma de base décrit ici (la v1 ne la fixait jamais : une base v1 porte `user_version` 0). La V3.6 passe à `user_version = 3` avec VAO-50 puis à `user_version = 4` avec VAO-51 ; la V3.7 (VAO-55) ajoute `agent_status` en `user_version = 5` ; voir « Changements de la V3.6 » et « Changements de la V3.7 ».
- Dates et heures : texte en UTC au format fixe `AAAA-MM-JJThh:mm:ssZ`, par exemple `2026-12-10T14:02:11Z`. Tout ce qu'écrit le code v2 passe par `timeutil.to_iso` : les microsecondes sont tronquées. L'ordre alphabétique est l'ordre chronologique. Les jours des statistiques sont découpés à l'heure de Paris au moment du calcul, jamais au stockage.
- Booléens : entier 0 ou 1.
- Vitesses : mégabits par seconde (1 Mb/s = 1 000 000 bits/s), nombres décimaux.
- Noms : anglais, en minuscules avec tirets bas. Descriptions : français.
- Un cycle de collecte (environ une minute) s'écrit dans une seule transaction.
- SQLite accepte NULL dans une colonne `TEXT PRIMARY KEY` hors table `WITHOUT ROWID` (particularité historique). Aucune contrainte `NOT NULL` n'est ajoutée au schéma ci-dessous : le code n'écrit jamais NULL dans `components.code`, `current_status.component` ni `entities.entity_id`.

## Vue d'ensemble

Les deux tables de coupures sont le cœur du modèle : seules les coupures sont stockées, et la disponibilité se calcule en retirant leur durée du temps réellement observé par l'agent.

&#91;embedded content: modèle relationnel · 8 tables, 32 colonnes, 3 relations\]

Trois relations seulement : chaque composant a un état courant et des coupures, et chaque entité a des coupures. Les autres tables sont reliées par leurs dates, pas par une clé.

| Table | Rôle | Alimentée par | Purgée |
| --- | --- | --- | --- |
| `components` | Les composants surveillés et leur libellé | Création de la base | Jamais |
| `current_status` | Dernier état connu de chaque composant, lu par l'écran d'accueil | Chaque cycle | Jamais |
| `component_outages` | Coupures des composants (Freebox, Home Assistant, Tapo) | Passage à « en panne » puis retour | Oui |
| `entities` | Les entités de Home Assistant connues | Chaque cycle | Oui, si plus aucune coupure |
| `entity_outages` | Coupures des entités (état « unavailable ») | Passage à « indisponible » puis retour | Oui |
| `observation_periods` | Périodes pendant lesquelles l'agent a tourné | Chaque cycle | Oui |
| `speed_samples` | Vitesses de la box, un échantillon par cycle | Chaque cycle où la Freebox répond | Oui |
| `kv` | Valeurs de fonctionnement de l'agent (inchangée depuis la v1) | L'agent | Jamais |
| `checks` | Contrôles bruts de la v1 (héritée) | Plus alimentée | Non, gardée comme filet de sécurité |

## Relations

| Relation | Cardinalité | Clé étrangère | Suppression du parent |
| --- | --- | --- | --- |
| `components` vers `current_status` | 1 à 1 | `current_status.component` vers `components.code` | Interdite |
| `components` vers `component_outages` | 1 à N | `component_outages.component` vers `components.code` | Interdite |
| `entities` vers `entity_outages` | 1 à N | `entity_outages.entity_id` vers `entities.entity_id` | Interdite : la purge supprime d'abord les coupures |

`observation_periods`, `speed_samples`, `kv` et `checks` n'ont aucune clé étrangère. Les périodes d'observation et les coupures se recoupent par leurs dates, pas par une clé.

## Schéma SQL

Le fichier de création de la base est celui-ci. La table `kv` existe déjà en v1 et ne change pas.

```sql
PRAGMA foreign_keys = ON;

CREATE TABLE components (
  code  TEXT PRIMARY KEY,
  label TEXT NOT NULL
);
INSERT INTO components (code, label) VALUES
  ('freebox', 'Freebox'), ('home_assistant', 'Home Assistant'),
  ('tapo', 'Appareils Tapo'), ('agent', 'Agent (PC)');

CREATE TABLE current_status (
  component    TEXT PRIMARY KEY REFERENCES components(code),
  ok           INTEGER NOT NULL CHECK (ok IN (0, 1)),
  detail       TEXT,
  metrics_json TEXT NOT NULL DEFAULT '{}',
  checked_at   TEXT NOT NULL
);

CREATE TABLE component_outages (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  component  TEXT NOT NULL REFERENCES components(code),
  started_at TEXT NOT NULL,
  ended_at   TEXT,
  end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped')),
  CHECK (ended_at IS NULL OR ended_at >= started_at),
  CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE UNIQUE INDEX ux_component_outages_open ON component_outages(component) WHERE ended_at IS NULL;
CREATE INDEX ix_component_outages_period ON component_outages(component, started_at);
CREATE INDEX ix_component_outages_end ON component_outages(ended_at);

CREATE TABLE entities (
  entity_id     TEXT PRIMARY KEY,
  friendly_name TEXT,
  domain        TEXT NOT NULL,
  first_seen_at TEXT NOT NULL,
  last_seen_at  TEXT NOT NULL
);
CREATE INDEX ix_entities_domain ON entities(domain);
CREATE INDEX ix_entities_last_seen ON entities(last_seen_at);

CREATE TABLE entity_outages (
  id         INTEGER PRIMARY KEY AUTOINCREMENT,
  entity_id  TEXT NOT NULL REFERENCES entities(entity_id),
  started_at TEXT NOT NULL,
  ended_at   TEXT,
  end_reason TEXT CHECK (end_reason IN ('recovered', 'agent_stopped', 'entity_removed')),
  CHECK (ended_at IS NULL OR ended_at >= started_at),
  CHECK ((ended_at IS NULL) = (end_reason IS NULL))
);
CREATE UNIQUE INDEX ux_entity_outages_open ON entity_outages(entity_id) WHERE ended_at IS NULL;
CREATE INDEX ix_entity_outages_period ON entity_outages(entity_id, started_at);
CREATE INDEX ix_entity_outages_end ON entity_outages(ended_at);

CREATE TABLE observation_periods (
  id           INTEGER PRIMARY KEY AUTOINCREMENT,
  started_at   TEXT NOT NULL,
  last_seen_at TEXT NOT NULL,
  CHECK (last_seen_at >= started_at)
);
CREATE INDEX ix_observation_periods_last ON observation_periods(last_seen_at);

CREATE TABLE speed_samples (
  sampled_at     TEXT PRIMARY KEY,
  rate_down_mbps REAL NOT NULL,
  rate_up_mbps   REAL NOT NULL,
  line_down_mbps REAL,
  line_up_mbps   REAL
) WITHOUT ROWID;
```

## Dictionnaire de données

### components

Les composants surveillés. Quatre lignes, créées avec la base.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `code` | TEXT | non | Identifiant technique du composant (clé primaire) | `freebox`, `home_assistant`, `tapo`, `agent` | `home_assistant` |
| `label` | TEXT | non | Nom affiché dans l'application | Texte en français | Home Assistant |

### current\_status

Une ligne par composant, écrasée à chaque cycle. C'est ce que lit `/status`.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `component` | TEXT | non | Composant concerné (clé primaire et étrangère vers `components.code`) | Un des quatre codes | `freebox` |
| `ok` | INTEGER | non | 1 si le dernier contrôle a réussi, 0 sinon | 0 ou 1 | 1 |
| `detail` | TEXT | oui | Texte court sur l'état | Texte libre | 7/8 en ligne |
| `metrics_json` | TEXT | non | Mesures du dernier contrôle | Objet JSON. Freebox : `down_mbps`, `up_mbps`, et `line_down_mbps`, `line_up_mbps` (présentes si la box les fournit). Home Assistant : `entities`. Tapo : `online`, `total`. Agent : vide | `{"online":7,"total":8}` |
| `checked_at` | TEXT | non | Heure du dernier contrôle | UTC | `2026-12-10T14:02:11Z` |

### component\_outages

Une ligne par coupure d'un composant. L'agent n'y figure jamais : sa disponibilité se lit dans `observation_periods`.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `id` | INTEGER | non | Identifiant de la coupure (clé primaire) | Auto-incrémenté | 412 |
| `component` | TEXT | non | Composant en coupure (clé étrangère vers `components.code`) | `freebox`, `home_assistant` ou `tapo` | `home_assistant` |
| `started_at` | TEXT | non | Heure du premier contrôle raté de la série | UTC | `2026-12-10T11:04:00Z` |
| `ended_at` | TEXT | oui | Fin de la coupure. Vide tant qu'elle est en cours | UTC, supérieure ou égale à `started_at` | `2026-12-10T12:31:00Z` |
| `end_reason` | TEXT | oui | Pourquoi la coupure est fermée. Vide si elle est en cours | `recovered` : le composant répond de nouveau. `agent_stopped` : l'agent s'est arrêté, la suite est inconnue | `recovered` |

### entities

Les entités de Home Assistant vues par l'agent, hors celles exclues par la configuration.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `entity_id` | TEXT | non | Identifiant Home Assistant (clé primaire) | `domaine.nom` | `switch.prise_bureau` |
| `friendly_name` | TEXT | oui | Nom lisible, mis à jour à chaque lecture | Texte libre | Prise du bureau |
| `domain` | TEXT | non | Partie de `entity_id` avant le point | `light`, `sensor`, `switch`… | `switch` |
| `first_seen_at` | TEXT | non | Première fois vue par l'agent | UTC | `2026-10-11T08:00:00Z` |
| `last_seen_at` | TEXT | non | Dernière fois présente dans la liste de Home Assistant, mise à jour à chaque cycle | UTC | `2026-12-10T14:02:00Z` |

### entity\_outages

Une ligne par coupure d'entité. Une entité est en coupure quand son état est « unavailable ». L'état « unknown » n'en est pas une.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `id` | INTEGER | non | Identifiant de la coupure (clé primaire) | Auto-incrémenté | 9 087 |
| `entity_id` | TEXT | non | Entité en coupure (clé étrangère vers `entities.entity_id`) | Identifiant Home Assistant | `switch.prise_bureau` |
| `started_at` | TEXT | non | Heure de passage à « unavailable » (ou de la première lecture si l'entité est vue déjà indisponible) | UTC | `2026-12-10T11:04:00Z` |
| `ended_at` | TEXT | oui | Fin de la coupure. Vide tant qu'elle est en cours | UTC, supérieure ou égale à `started_at` | `2026-12-10T14:10:00Z` |
| `end_reason` | TEXT | oui | Pourquoi la coupure est fermée. Vide si elle est en cours | `recovered` : l'entité répond de nouveau. `agent_stopped` : l'agent s'est arrêté. `entity_removed` : l'entité n'existe plus dans Home Assistant | `recovered` |

### observation\_periods

Les périodes pendant lesquelles l'agent a tourné. Seul le temps observé compte dans les pourcentages de disponibilité.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `id` | INTEGER | non | Identifiant de la période (clé primaire) | Auto-incrémenté | 31 |
| `started_at` | TEXT | non | Démarrage de la période : démarrage de l'agent, ou reprise après un arrêt de plus de 3 minutes | UTC | `2026-12-09T20:15:00Z` |
| `last_seen_at` | TEXT | non | Dernier cycle terminé, mis à jour à chaque cycle. Après un arrêt, c'est la fin de la période | UTC, supérieure ou égale à `started_at` | `2026-12-10T14:02:00Z` |

### speed\_samples

Un échantillon par cycle, uniquement quand la Freebox répond. Une absence d'échantillon n'est pas une vitesse nulle.

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `sampled_at` | TEXT | non | Heure de l'échantillon (clé primaire) | UTC | `2026-12-10T14:02:00Z` |
| `rate_down_mbps` | REAL | non | Trafic descendant à cet instant | Mb/s | 42.3 |
| `rate_up_mbps` | REAL | non | Trafic montant à cet instant | Mb/s | 8.1 |
| `line_down_mbps` | REAL | oui | Débit descendant de la ligne (sa capacité), lu dans le champ `bandwidth_down` de `/connection/` (bits/s convertis ; à confirmer sur la box réelle). Vide si la Freebox ne le fournit pas | Mb/s | 940.0 |
| `line_up_mbps` | REAL | oui | Débit montant de la ligne (champ `bandwidth_up`). Vide si la Freebox ne le fournit pas | Mb/s | 600.0 |

### kv (inchangée)

| Colonne | Type | Null | Description | Valeurs ou format | Exemple |
| --- | --- | --- | --- | --- | --- |
| `key` | TEXT | non | Nom de la valeur (clé primaire) | Texte | `alert_state` |
| `value` | TEXT | non | Contenu | `alert_state` : JSON avec la série d'échecs, l'heure du premier échec et l'état d'envoi de l'alerte | `{...}` |

### checks (héritée de la v1)

Une ligne par contrôle de composant : composant, résultat, détail, mesures en JSON et heure du contrôle. Colonnes lues dans le code v1 : id, component, ok, detail, metrics\_json, checked\_at. La table n'est plus alimentée. Elle sert à la conversion du premier démarrage, puis reste en place comme filet de sécurité.

## Règles de cohérence

- Une seule coupure ouverte à la fois par composant et par entité (index unique partiel).
- Une coupure est ouverte, ou fermée avec une heure de fin et un motif renseignés ensemble. L'heure de fin n'est jamais antérieure au début.
- `current_status` contient toujours exactement une ligne par composant.
- L'agent n'a pas de coupure : le temps où il ne tourne pas est simplement absent de `observation_periods`.
- Quand Home Assistant ne répond pas, aucune coupure d'entité n'est ouverte.
- Une coupure d'entité s'ouvre sur l'état exactement « unavailable » ; « unknown » n'en ouvre pas.
- Le temps non observé n'est jamais compté : si `last_seen_at` de la période courante date de plus de 3 minutes (arrêt, veille ou hibernation du PC) ou est postérieur à l'instant courant (horloge reculée), la période est fermée à `last_seen_at`, les coupures ouvertes (composants et entités) sont fermées en `agent_stopped` à `MAX(started_at, MIN(last_seen_at, maintenant))`, puis une nouvelle période s'ouvre. Cette règle vaut au démarrage comme pendant l'exécution.

## Conservation et purge

La limite est « maintenant moins 65 jours ». La purge a lieu chaque nuit, dans cet ordre.

| Ordre | Table | Ce qui est supprimé |
| --- | --- | --- |
| 1 | `entity_outages` | Coupures fermées dont `ended_at` est antérieur à la limite |
| 2 | `component_outages` | Coupures fermées dont `ended_at` est antérieur à la limite |
| 3 | `speed_samples` | Échantillons dont `sampled_at` est antérieur à la limite |
| 4 | `observation_periods` | Périodes dont `last_seen_at` est antérieur à la limite (jamais la dernière période) |
| 5 | `entities` | Entités non vues depuis la limite et sans aucune coupure restante |

Les coupures en cours ne sont jamais purgées. Une coupure qui chevauche la limite est conservée entière, et les calculs la tronquent à la fenêtre demandée. Les tables `components`, `current_status` et `kv` ne sont jamais purgées.

Ordre de grandeur : `speed_samples` compte environ 94 000 lignes sur 65 jours (1 440 par jour), soit quelques mégaoctets. Les autres tables restent bien plus petites : une ligne par coupure ou par arrêt, pas par contrôle.

## Calcul de la disponibilité

Sur une fenêtre donnée :

- Composant : 1 moins (durée des coupures du composant, limitée à la fenêtre et au temps observé) divisé par (temps observé dans la fenêtre).
- Entité : même calcul, avec un temps observé auquel on retire en plus les coupures du composant `home_assistant`, car pendant ce temps les entités ne sont pas lisibles.
- Une coupure en cours compte jusqu'à l'instant du calcul.
- Fenêtre = [maintenant - `days`, maintenant]. Le temps observé d'une période est [`started_at`, `last_seen_at`], sauf pour la dernière période, prolongée jusqu'à maintenant si l'écart est d'au plus 3 minutes. Le temps observé d'une entité est limité à [`first_seen_at`, `last_seen_at` prolongé de la même façon].
- `total_downtime_s` et `longest_outage_s` portent sur coupure ∩ fenêtre ∩ temps observé ; `outage_count` compte les coupures qui chevauchent la fenêtre, sans les fermetures `agent_stopped` de durée nulle. Sans temps observé dans la fenêtre, la disponibilité est `null` (jamais de division par zéro).
- Séries par jour : chaque date `Europe/Paris` (ou le fuseau configuré) touchée par la fenêtre, par ordre croissant, `null` sans temps observé. Pourcentages arrondis à 3 décimales, vitesses à 2, durées en secondes entières.
- Chaque résultat porte aussi la part de la fenêtre réellement observée, pour signaler des données partielles.

## Changements par rapport à la conception

- La conception parlait d'une table unique `outages` avec une colonne de type. Je propose deux tables, `component_outages` et `entity_outages`, pour avoir de vraies clés étrangères et des contraintes propres à chaque type.
- Ajout de la table `components` : elle donne un endroit unique aux libellés (jusqu'ici dans le code de l'API) et fixe la liste des composants valides.
- Ajout de la colonne `end_reason`, pour distinguer une coupure terminée normalement d'une coupure fermée parce que l'agent s'est arrêté (durée réelle inconnue).
- Suppression de la clé étrangère en cascade : la suppression d'un parent est interdite, pour qu'un historique ne disparaisse pas par accident.

## Passage de la v1 à la v2

Au premier démarrage de la nouvelle version, si la table `checks` existe et que `user_version` est inférieur à 2 (la v1 le laissait à 0) : créer les nouvelles tables, convertir les lignes de `checks` en coupures et en échantillons de vitesse, déduire les périodes d'observation des lignes du composant `agent` (un trou de plus de 3 minutes est un arrêt), puis passer `user_version` à 2, le tout dans une seule transaction. Une base neuve (sans `checks`) reçoit directement le schéma v2. Le SQL du schéma (sans `IF NOT EXISTS`, avec l'insertion dans `components`) ne s'exécute que si `user_version` est inférieur à 2 ; `kv` est créée avec `IF NOT EXISTS`. `checks` reste intacte. Vérifié sur le code v1 (commit e12fb6e) : ses colonnes sont `id` (entier, clé primaire auto-incrémentée), `component`, `ok` (0 ou 1), `detail`, `metrics_json` et `checked_at`, au format `AAAA-MM-JJThh:mm:ss.ffffff+00:00`, converti en `…Z` à la migration. Index de `checks` : `idx_checks_checked_at` et `idx_checks_component_checked_at`. Les métriques Freebox y sont nommées `down_mbps` et `up_mbps` (le débit de ligne n'y figure pas) ; celles de Home Assistant `entities`, celles de Tapo `online` et `total`.

## Formes de l'API de statistiques

Lecture seule, jeton Bearer. `days` : entier >= 1 (sinon 422), 60 par défaut, plafonné à `keep_days` ; la réponse porte la valeur effective. Depuis VAO-26, l'application Android envoie à ces routes la période choisie une fois dans Statistiques (7, 30 ou 60 jours, 60 par défaut), la même pour `/stats/components`, `/stats/box`, `/stats/entities` et `/stats/entities/{id}`. `/stats/entities` : `limit` 500 par défaut et 1000 au plus (au-delà : 422), `offset` >= 0. `/stats/components` liste `freebox`, `home_assistant`, `tapo` et, depuis la V3.7 (VAO-56), `agent` (libellés lus dans `components`) ; `/stats/box` reprend la disponibilité de la Freebox et ajoute les vitesses (`speeds.summary` porte les quatre plages et, depuis la V3.8, `max_at` : horodatage du pic descendant, `null` sans mesure). Sans service de statistiques : 503 `{"error": "stats_unavailable"}`. Entité inconnue : 404 `{"error": "entity_not_found"}`. Les horodatages de ces réponses sont au format `…Z` ; `/status` garde l'ISO 8601 avec décalage de la v1. Entités triées par disponibilité croissante (`null` en dernier, puis `entity_id`).


## Changements de la V3.5

- **VAO-17** : aucun changement de mod?le de donn?es (ni agent, ni API, ni base SQLite, ni mod?le de l'application). L'?tat ? p?rim? ? est un choix d'affichage calcul? c?t? application.
- **VAO-16** : aucun changement de mod?le de donn?es. L'?tat ? Aucun agent configur? ? est un ?tat de l'interface calcul? c?t? application (adresse vide) ; aucun appel r?seau.
- **VAO-18** : aucun changement de modèle de données (ni agent, ni API, ni base SQLite, ni modèle de l'application). Les quatre cas de liste vide et leurs boutons sont un choix d'affichage calculé côté application, à partir du total d'entités, du filtre et de la recherche.

## Changements de la V3.6

Ordre imposé : **VAO-50 → VAO-52 → VAO-51**. VAO-51 et VAO-52 ne sont jamais développés en parallèle : ils touchent aux mêmes fichiers agent et enchaînent deux migrations.

### VAO-50 — schéma v3

- `PRAGMA user_version = 3`. Aucune table nouvelle.
- `component_outages.end_reason` accepte en plus `device_removed` : une coupure d'appareil Meross retiré du registre Home Assistant est fermée sans durée fictive.
- Un composant par appareil Meross déjà connu de HA, code `meross:<entity_id>`, ajouté à `components` et `current_status` ; son historique utilise `component_outages` comme les composants d'infrastructure.
- La bannière d'Accueil ne compte pas ces composants : depuis V3.6, son décompte passe à « 3 composants » (Freebox, Home Assistant, Agent sur le PC). Appareils Tapo reste visible dans la carte sans entrer dans le niveau global.

### VAO-52 — aucun changement de structure

- `PRAGMA user_version` reste à 3. Les composants dérivés des appareils HA utilisent le code `ha:<device_id>` dans `components`, `current_status` et `component_outages`.
- Domaines suivis : `media_player`, `camera`, `cover`, `climate`, `vacuum`, `alarm_control_panel`, `lock`, `fan`. Exclus : `device_tracker`, `sensor`, `binary_sensor`, `switch`, `light`.
- État : entité principale par domaine, repli « au moins une entité répond » ; seul `unavailable` prolongé compte comme panne. Deux cycles consécutifs ouvrent une coupure, le retour la ferme immédiatement, `device_removed` (VAO-50) clôt un appareil retiré.
- `/status` et `/stats/components` portent ces composants en plus des quatre existants ; aucune route nouvelle, aucun champ nouveau dans `/entities`.
- Modèle de l'application : la section « Appareils » de l'Accueil dérive de ces composants. Décision utilisateur : une seule section « Appareils » remplace les sections « Composants » et « Appareils » séparées, avec quatre lignes d'infrastructure puis une seule ligne « Appareils suivis ».

### VAO-51 — schéma v4

- `PRAGMA user_version = 4`. Nouvelle table `network_devices` : MAC, libellé ou nom d'hôte (facultatif), premier et dernier visa, avec rapprochement MAC puis nom normalisé.
- Depuis VAO-61, l'inventaire a plusieurs sources (Freebox et mesh Deco) ; elles sont fusionnées par MAC avant l'écriture, le schéma ne change pas.
- Historique de présence dans `component_outages` avec code `net:<mac>` ; `device_removed` (déjà accepté en v3) ferme une coupure si l'appareil disparaît définitivement.
- Route `/network` en lecture seule, sans adresse IP ; carte « Réseau » sur l'Accueil à part de la section « Appareils ».
- « Inconnu » quand aucun nom d'hôte n'est disponible ; un appareil absent depuis plus de 7 jours est hors décompte ; purge à 65 jours comme les autres historiques.
- Alertes : tout nouvel appareil avec nom donne lieu à une notification ; les MAC localement administrées sont exclues ; une notification par cycle au plus, jamais deux fois la même MAC.

### VAO-53 — aucune changement de modèle

- Aucun modèle de données (ni agent, ni API, ni base SQLite, ni modèle de l'application) ; la règle « la bannière d'Accueil ne compte que Freebox, Home Assistant et Agent sur le PC (3 composants) » est mise en œuvre côté application (`bannerComponents` dans `ui/HomeBanner.kt`).

## Changements de la V3.7

### VAO-56 — `agent` dans `/stats/components`

- `STATS_COMPONENTS` inclut `agent` : la réponse liste les quatre composants d'infrastructure dans l'ordre `freebox`, `home_assistant`, `tapo`, `agent`, puis les composants dynamiques. Disponibilité calculée sur le temps observé comme les autres (l'agent n'a jamais de ligne dans `component_outages`) ; sans mesure, `availability_pct` vaut `null`. Aucun changement de schéma (`user_version` reste à 5).

### VAO-57 / VAO-60 — aucun changement de modèle

- VAO-57 déplace la rangée Scan dans la carte « Appareils » ; VAO-60 renomme l'application affichée (« VaoHome_IA », `applicationId` inchangé). Ni l'agent, ni son API, ni le schéma ne changent.

### VAO-55 — état de l'agent dans `/status`

- Schéma v5 (déjà migré en 3.6.3) : table `agent_status` (ligne unique, `status` ok/error/offline, `last_success`, `last_seen_at`, `error_count`, `updated_at` en secondes epoch UTC). `record_agent_status` corrigée par la V3.7 (mise à jour de `last_success` seulement sur succès).
- `/status` : le composant `agent` porte en plus, quand la table est lue, `agent_status`, `agent_last_success` et `agent_last_seen` (epoch s ; absents chez un agent plus ancien). Aucune route nouvelle ; l'application lit ces champs en optionnels.

## Changements de la V3.8

### VAO-23 — `max_at` dans le résumé des vitesses de `/stats/box`

- `speeds.summary` gagne `max_at` (texte ISO `…Z` ou `null`) : `sampled_at` de l'échantillon du pic descendant (`rate_down_mbps.max`), le premier dans l'ordre du temps à égalité, `null` sans mesure. `speeds.daily[]` ne change pas (mêmes `date` et quatre plages).
- Côté application, `SpeedSummary.maxAt` est optionnel (`null` par défaut, donc un agent ancien reste lisible) ; l'écran Statistiques l'affiche sous « Pic instantané » au format court existant (`formatSince`, fonction `peakAtLabel` de `Format.kt`).
- Aucun changement de schéma SQLite : la valeur se déduit des lignes `speed_samples` déjà conservées.

## Changements de la V3.8.1

### VAO-26 — paramètre `days` côté application

- Aucun changement de modèle de données (ni agent, ni API, ni base SQLite) : `days` existe déjà sur `/stats/components`, `/stats/box`, `/stats/entities` et `/stats/entities/{id}`, plafonné par l'agent à `keep_days` (valeur effective renvoyée dans `days`).
- Modèle de l'application : `PeriodModel.kt` (`DEFAULT_PERIOD` = 60, `clampPeriod(days, keepDays)`, `periodLabel(days)`), période unique gardée dans `MainNav` (`rememberSaveable`) et transmise à `StatsViewModel`, `EntityListViewModel` et `EntityDetailViewModel` ; `StatsSource.statsEntities` et `statsEntity` prennent `days` avec 60 par défaut. Les libellés (« N jours », « Disponibilité sur N jours ») suivent cette période.
