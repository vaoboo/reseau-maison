# Application Android v2 : conception de l'interface

Dec 10, 2026 · @Maitre Kris

## Objectif et périmètre

La v2 remplace la liste de pastilles de la v1 par une vraie application Material 3, avec trois onglets (Accueil, Statistiques, Entités), une icône d'application et les statistiques de disponibilité sur 60 jours fournies par l'agent. Elle reste en **lecture seule** : aucun ordre, aucun contrôle Gemini (prévu plus tard).

- **Dans la v2 :** nouvelle interface, navigation par onglets, écrans Statistiques, écran de détail d'une entité avec son historique de coupures, icône, thème clair et sombre.
- **Hors v2 :** commandes, Gemini, notifications côté téléphone (l'alerte « Home Assistant hors ligne depuis plus d'1 h » passe toujours par ntfy), deuxième point d'observation hors Freebox.
- **Prérequis :** l'agent v2 (plan « Statistiques de disponibilité ») doit tourner et exposer `/stats/*`. Sans lui, l'onglet Statistiques affiche un message « statistiques indisponibles » et le reste fonctionne comme en v1.

Les maquettes sont sur le [canevas de conception](https://claude.ai/artifact/EWGEEErxSJPYAGUaKYNQ3z) ; tous les chiffres qui y figurent sont des exemples inventés.

## Écrans

La barre de navigation du bas porte trois onglets. Les règles v1 restent : rafraîchissement toutes les 30 s tant que l'écran est visible, composant gris (jamais vert) si la dernière mesure a plus de 5 minutes ou si l'agent est injoignable, bandeau rouge « agent injoignable » au-dessus des dernières valeurs connues.

| Écran | Contenu | Source |
| --- | --- | --- |
| Accueil | Titre « VaoHome ». Bandeau de synthèse (tout va bien, ou nombre de composants en panne) avec la pastille « VPN actif » quand le téléphone passe par un VPN, deux indicateurs (disponibilité de la box sur 30 jours, débit descendant moyen sur 7 jours, lus sur /stats/box), puis une carte par composant : Freebox (débits descendant et montant), Home Assistant (nombre d'entités), Appareils Tapo (x sur y en ligne), Agent sur le PC (âge du dernier contrôle). Un appui sur Home Assistant ouvre Entités. | `/status` |
| Statistiques | Sélecteur de période (7, 30, 60 jours). Courbe de la vitesse descendante (moyenne, minimum, maximum), puis une bande jour par jour par composant (vert disponible, rouge avec coupure) avec le taux, le nombre de coupures et la plus longue. Pour la Freebox : débits moyens, minimum et maximum par jour, descendant et montant. Pourcentage de temps observé, pour que les périodes PC éteint ne passent pas pour des pannes. | `/stats/components`, `/stats/box` |
| Entités | Recherche, puces de filtre (Toutes, Indisponibles avec leur nombre, un domaine à la fois) et liste groupée par domaine. Chaque ligne montre l'état courant et la disponibilité sur 60 jours ; une entité coupée en ce moment passe en rouge avec une icône d'alerte et le temps écoulé depuis la coupure. L'écran s'ouvre sur « Toutes ». | `/entities`, `/stats/entities` |
| Détail d'une entité | État, attributs triés (v1), puis disponibilité, courbe journalière et liste des coupures avec début, fin et motif (rétablie, agent arrêté, entité supprimée). | `/entities`, `/stats/entities/{id}` |
| Réglages | URL de l'agent et jeton, inchangés (stockage chiffré). Accessible par l'icône d'engrenage de la barre du haut. | local |

Les indicateurs de disponibilité changent de couleur selon trois seuils : vert ≥ 99 %, orange ≥ 95 %, rouge en dessous. Un trait de couleur n'est jamais seul : le pourcentage et une icône accompagnent chaque pastille, pour rester lisible en thème sombre et pour un daltonien.

Libellés : l'agent renvoie des identifiants (`freebox`, `home_assistant`, `tapo`, `agent`) et ses propres libellés ; l'application affiche les siens (Freebox, Home Assistant, Appareils Tapo, Agent sur le PC). L'icône du lanceur s'appelle « Réseau maison » ; le titre de l'écran d'accueil est « VaoHome ». La pastille « VPN actif » se déduit du réseau actif du téléphone (transport VPN), pas d'une requête à l'agent.

## Données lues par l'application

Toutes les requêtes portent `Authorization: Bearer <jeton>` et passent par le VPN de la Freebox. Les formes de réponse de `/stats/*` sont celles du plan v2 (tâche 8) ; l'app les décode avec `ignoreUnknownKeys`, comme `/status` aujourd'hui.

| Requête | Champs utilisés par l'app |
| --- | --- |
| `GET /status` | `components[]` : `id`, `label`, `ok`, `detail`, `metrics` (`down_mbps`, `up_mbps`, `entities`, `online`, `total`), `checked_at` |
| `GET /stats/components` | `days`, `observed_pct`, `components[]` : `id`, `label`, `availability_pct`, `outage_count`, `total_downtime_s`, `longest_outage_s`, `daily[]` (`date`, `availability_pct`) |
| `GET /stats/box` | `availability` (même forme qu'un composant), `speeds.summary`, `speeds.daily[]` : `date`, `rate_down_mbps`, `rate_up_mbps`, `line_down_mbps`, `line_up_mbps` (chacun `avg`, `min`, `max`) |
| `GET /stats/entities?limit&offset` | `total`, `entities[]` : `entity_id`, `friendly_name`, `domain`, `availability_pct`, `outage_count`, `longest_outage_s`, `currently_down` |
| `GET /stats/entities/{entity_id}` | `availability_pct`, `observed_pct`, `outages[]` (`started_at`, `ended_at`, `end_reason`), `daily[]` |

Ces lectures sont plus lourdes que `/status` : l'app les charge à l'ouverture de l'onglet et par geste de rafraîchissement, sans boucle de 30 s. Les statistiques sont calculées par l'agent, jamais par le téléphone. Une réponse 404 sur `/stats/*` (agent encore en v1) donne « statistiques indisponibles », pas une erreur d'authentification.

Paramètre de période : les endpoints acceptent déjà, d'après le plan v2, un paramètre `days` (entier de 1 à 65, 60 par défaut) ; l'application envoie 7, 30 ou 60 selon le sélecteur.

## Icône et identité visuelle

**Icône retenue : variante B**, la façade de la maison dessinée d'après la photo, sur un fond vert-bleu dégradé vers le bleu `#0B57D0`, avec des ondes Wi-Fi concentriques et une ombre au sol. Elle n'est pas encore validée définitivement : le fond a été refait pour être moins uniformément bleu, et la personne doit le confirmer sur le canevas.

- **Format Android :** icône adaptative (premier plan 108 dp avec zone sûre de 66 dp, arrière-plan séparé) plus icône monochrome pour les thèmes Android 13 ; la façade et les ondes passent au premier plan, le dégradé va dans l'arrière-plan.
- **Style :** Material 3, police Roboto, bleu principal `#0B57D0`, coins arrondis, icônes Material. Thème clair et sombre suivant le système.
- **États :** vert pour « OK », rouge pour « en panne », gris pour « inconnu ou périmé » (inchangé par rapport à la v1), avec une icône en plus de la couleur.

## Architecture Android

Cette section s'appuie sur le code v1 lu dans le dépôt (paquet `fr.maison.reseau`, Compose, Material 3, OkHttp, kotlinx.serialization, minSdk 26). Aujourd'hui la navigation est une énumération `Screen` mémorisée dans `MainActivity`, sans bibliothèque de navigation, et `ApiClient.kt` contient le client `AgentApi` et ses modèles.

| Changement | Détail |
| --- | --- |
| Navigation | Garder l'énumération `Screen` (pas de nouvelle dépendance) et ajouter une `NavigationBar` à trois onglets dans `MainActivity`. Le retour depuis le détail ramène à Entités ; les identifiants ne sont toujours pas stockés dans l'état sauvegardé. |
| Client API | Ajouter à `AgentApi` `statsComponents`, `statsBox`, `statsEntities`, `statsEntity`. Ajouter à `ApiResult` un cas `NotFound` (404) distinct de `Unreachable`, pour le message « statistiques indisponibles ». Modèles `@Serializable` dans un fichier `StatsModel.kt`. |
| État | `StatsViewModel` (période choisie, états chargement, données, indisponible, injoignable, non autorisé), sur le modèle de `MainViewModel` : un seul rafraîchissement en vol à la fois. `EntityListViewModel` reçoit le mode « Disponibilité ». |
| Graphiques | Dessin direct avec `Canvas` de Compose : barres ou courbe de disponibilité par jour, bande min–max des débits. Aucune bibliothèque de graphiques ajoutée. |
| Icônes | Icônes Material ajoutées comme ressources vectorielles du projet (pas de dépendance `material-icons-extended`, qui alourdit l'APK). |
| Thème | `Theme.kt` avec schéma de couleurs clair et sombre, couleurs d'état (vert, orange, rouge, gris) et formes ; `MaterialTheme` de `MainActivity` l'utilise. |
| Ressources | Icône adaptative dans `res/mipmap-anydpi-v26`, textes dans `strings.xml` (français). |
| Version | `versionName` 2.0, `versionCode` 2. |

Les tests suivent le style existant : JUnit, `MockWebServer` pour le client, `kotlinx-coroutines-test` pour les modèles de vue. Nouveaux tests : décodage de chaque réponse `/stats/*`, 404 → indisponible, 401 → non autorisé, seuils de couleur, formatage des durées de coupure. Les tests v1 de `Staleness`, `EntityModel` et `AgentUrl` ne changent pas.

## Documents liés et points ouverts

Selon la règle du projet, chaque évolution met à jour la conception, le plan et les modèles de données. Cette conception n'ajoute aucune table : le modèle de données ne change pas. Le plan v2 de l'agent prévoit déjà le paramètre (`days`), et le plan Android est rédigé dans un document séparé. Fichiers du dépôt : `doc/superpowers/specs/2026-12-10-app-v2-design.md` et `doc/superpowers/plan/2026-12-10-app-v2.md`.

Décisions retenues pour lancer le développement (à contester si besoin, rien ne les fige) :

- Écran Entités : ouverture sur « Toutes », comme sur la maquette.
- Seuils de couleur 99 % et 95 %, périodes 7, 30 et 60 jours : retenus tels que proposés, regroupés dans un seul fichier de constantes.
- Les endpoints `/stats/*` acceptent le paramètre `days` (entier de 1 à 65, 60 par défaut) : déjà prévu au plan de l'agent v2, l'application envoie 7, 30 ou 60. `/stats/entities` prend aussi `limit` (500 par défaut, 1000 au plus), ajouté au plan de l'agent (tâche 8).
- Icône : variante B, nom « Réseau maison ». Elle reste à confirmer à l'œil sur un vrai téléphone (fond dégradé, masque rond).

Écarts constatés à la réalisation (réponses réelles de l'agent) :

- `/stats/box` : `availability` est un objet de même forme qu'un composant (pas un nombre) ; `speeds.summary` a quatre plages (`rate_down_mbps`, `rate_up_mbps`, `line_down_mbps`, `line_up_mbps`, chacune `avg`, `min`, `max` ou `null`). KPI d'accueil : disponibilité box 30 j = `statsBox(30).availability.availabilityPct`, débit moyen 7 j = `statsBox(7).speeds.summary.rateDown.avg`.
- `/stats/components` renvoie 3 composants (freebox, home_assistant, tapo), jamais `agent` ; pourcentages arrondis à 3 décimales par l'agent, affichés avec une décimale. `/stats/entities/{id}` : 404 `{"error":"entity_not_found"}`, `days` invalide : 422, horodatages `YYYY-MM-DDThh:mm:ssZ`.
- Les statistiques ne sont jamais relevées en boucle : les KPI de l'accueil se chargent à l'ouverture de l'accueil, l'onglet Statistiques à son ouverture et au changement de période. Agent injoignable : bandeau rouge « Agent injoignable » au-dessus des dernières valeurs en gris ; « Données périmées » (gris) seulement pour des données anciennes mais joignables.

Point ouvert : l'icône (variante B simplifiée à la réalisation) reste à confirmer à l'œil sur un vrai téléphone (rond, thème monochrome). L'essai sur téléphone avec le VPN est laissé à l'utilisateur.

Plan de réalisation Android : voir le document « Application Android v2 : plan de réalisation ».
