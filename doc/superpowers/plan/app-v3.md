# Application Android V3 : plan de réalisation

Dec 10, 2026 · @Maitre Kris

## Consignes aux agents

Ce plan construit l'application Android V3 décrite dans la spécification [Application Android V3 : spécification conforme aux maquettes](https://claude.ai/artifact/8BJCaCfHM5Lfbhse84rPrf). La maquette `V2_Application_réseau_maison_maquettes_de_l_interface.html` (dossier `doc/superpowers/maquettes/`) fait foi pour tout aspect visuel.

Le plan [Application Android v2 : plan de réalisation](https://claude.ai/artifact/MoLKzPYgfa1fvnyLHRGV7H) reste la source pour le contrat d'API, les modèles `StatsModel`, `ApiClient`, `StatsViewModel` et les formats . Ses tâches T3, T4 et T5 (modèles, client d'API, formats, état VPN, StatsViewModel) sont à faire d'abord, telles quelles. Ses tâches T1, T2 et T6 à T10 sont remplacées par les tâches V3 ci-dessous.

Règles :

- Ne fais ni merge ni push sans demander.
- Ne copie jamais `config.toml`, un jeton, l'adresse privée de l'agent ni le topic ntfy dans le dépôt ou dans l'APK.
- Pas de nouvelle dépendance : pas de bibliothèque de navigation, de graphiques ni `material-icons-extended`.
- Ordre des tâches V3-1 à V3-9 ; test d'abord (TDD) pour toute logique pure ; une tâche = un commit.
- Quand une tâche change le comportement, mets à jour dans le même commit la spécification, ce plan et les modèles de données du dossier `doc/superpowers/`.
- Package `fr.maison.reseau`, min SDK 26, version 3.0 (versionCode 3).

## Fichiers créés ou modifiés

Chemins sous `app/src/main/java/fr/maison/reseau/` sauf mention contraire.

| Fichier | Action | Tâche |
| --- | --- | --- |
| `ui/Theme.kt` | créer : jetons clairs et sombres, `AppTheme`, `ThemeMode` | V3-1 |
| `ThemePrefs.kt` (racine du paquet) | créer : lecture et écriture de `theme_mode` | V3-1 |
| `ui/Icons.kt` | créer : icônes vectorielles dessinées à la main | V3-2 |
| `ui/Components.kt` | créer : carte, bannière, pastille, ligne, bande de jours, barre du haut | V3-2 |
| `res/drawable/ic_launcher_foreground.xml`, `ic_launcher_background.xml`, `ic_launcher_monochrome.xml` | créer : icône B | V3-3 |
| `res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` | créer ou remplacer | V3-3 |
| `res/values/strings.xml`, `app/build.gradle.kts` | modifier : nom « Réseau maison », version 3.0 / 3 | V3-3 |
| `ui/MainNav.kt` | créer : barre du bas, `Screen`, routage | V3-4 |
| `ui/HomeScreen.kt` | créer : Accueil, `HomeBanner` | V3-5 |
| `ui/StatsScreen.kt`, `ui/SpeedChart.kt`, `ui/ChartGeometry.kt` | créer : Statistiques (la bande de jours est `DayStrip` de `ui/Components.kt`, pas de `ui/DailyStrip.kt`) | V3-6 |
| `ui/EntitiesScreen.kt` | créer : liste, recherche, filtres | V3-7 |
| `ui/EntityDetailScreen.kt` | créer : Détail | V3-8 |
| `ui/SettingsScreen.kt` | créer ou modifier : Réglages et Apparence | V3-9 |
| `MainActivity.kt` | modifier : thème, navigation | V3-1, V3-4 |
| `app/src/test/...` | tests de `ThemePrefs`, `HomeBanner`, géométrie du graphique, fusion des entités | chaque tâche |
| `doc/superpowers/maquettes/` | remplacer par la maquette fournie | démarrage |

L'agent Python, la base SQLite et l'API ne sont pas modifiés par la V3.

## Tâches

Prérequis : T3, T4, T5 du plan v2 faites (modèles, `ApiClient`, `Format.kt`, `VpnState`, `StatsViewModel`) et la maquette copiée dans `doc/superpowers/maquettes/`. Chaque tâche se termine par `./gradlew testDebugUnitTest assembleDebug` vert et un commit.

### V3-1 : thème clair et sombre

- [x] Écrire d'abord `ThemePrefsTest` : par défaut `system` ; écrire `dark` puis relire donne `dark` ; une valeur inconnue relue donne `system`.
- [x] Créer `ThemePrefs` (SharedPreferences, clé `theme_mode`) et `enum ThemeMode { System, Light, Dark }`.
- [x] Dans `Theme.kt`, déclarer une classe `AppColors` avec les 20 jetons du tableau de la section « Thème clair et sombre » de la spécification (valeurs exactes), deux instances `LightColors` et `DarkColors`, un `CompositionLocal` `LocalAppColors`, et `AppTheme(mode, content)` qui choisit sombre si `mode == Dark` ou si `mode == System` et `isSystemInDarkTheme()`.
- [x] `AppTheme` construit aussi `lightColorScheme` / `darkColorScheme` Material 3 (primary, primaryContainer, background, surface) à partir des mêmes jetons, et règle les barres système (`enableEdgeToEdge`, icônes claires ou sombres).
- [x] `MainActivity` lit `ThemePrefs` dans un `StateFlow` et enveloppe l'application dans `AppTheme`.

### V3-2 : icônes et composants communs

- [x] Dans `Icons.kt`, dessiner en `ImageVector` : coche, avertissement, cadenas, actualiser, trois points, retour, maison, graphique, liste, ampoule, capteur, prise, engrenage, recherche, serveur, Wi-Fi, ordinateur.
- [x] Dans `Components.kt`, créer `AppCard`, `StatusBanner(level, title, subtitle, content)`, `StatusChip(level, text)`, `IconBadge(size, tint)`, `ListRow(height, ...)`, `DayStrip(days, down)`, `TopBar(title, actions, onBack)`. Tailles et rayons de la table « Composants communs » de la spécification, couleurs lues uniquement dans `LocalAppColors`.
- [x] Ajouter une `@Preview` clair et sombre par composant.

### V3-3 : icône B, nom et version

- [x] Recopier les paramètres de la section « Icône B » en `ic_launcher_background.xml` (dégradé #12B5A5 → #0B57D0 et ondes) et `ic_launcher_foreground.xml` (maison, ombre, pastille Wi-Fi), vecteur 108 × 108 dp, viewport 512, contenu dans la zone sûre de 66 %.
- [x] Créer `ic_launcher_monochrome.xml` (silhouette maison et Wi-Fi) et les deux `ic_launcher*.xml` adaptatifs avec la balise `monochrome`.
- [x] `strings.xml` : `app_name` = « Réseau maison » ; `build.gradle.kts` : `versionName` « 3.0 », `versionCode` 3.
- [ ] Vérification visuelle (B8, sans émulateur) : à faire par l'utilisateur sur le téléphone, voir `doc/superpowers/verification-v3.md`.

### V3-4 : navigation

- [x] `MainNav.kt` : `NavigationBar` à trois onglets (Accueil, Statistiques, Entités) avec les dimensions de la spécification ; le Détail et les Réglages s'affichent sans barre. Le geste Retour du système ferme le Détail puis les Réglages.

### V3-5 : Accueil

- [x] Test d'abord pour `homeBanner(statuses, vpn, agentReachable, now)` (ajout : VPN coupé mais agent joignable = bannière normale, données de plus de 5 min = « Données périmées ») : tout en ligne, un composant en panne, plusieurs en panne, agent injoignable, VPN coupé. Il retourne niveau, titre et détail exacts du tableau de la spécification.
- [x] `HomeScreen` : barre « VaoHome » avec Actualiser et Plus d'options (menu : Réglages), bannière avec pastille VPN dedans, deux cartes de chiffres, section « Composants » en une carte de quatre lignes.

### V3-6 : Statistiques

- [x] Test d'abord pour la géométrie du graphique : points répartis sur la largeur, trous pour les jours sans mesure, échelle haute arrondie (60 Mb/s pour un maximum de 58).
- [x] `StatsScreen` : sélecteur 7 / 30 / 60 jours, carte « Vitesse descendante » avec pastille de disponibilité et trois chiffres, carte « Disponibilité, jour par jour » avec une bande par composant et la note de coupures. États chargement, erreur, non autorisé comme dans le plan v2.

### V3-7 : Entités

- [x] Test d'abord pour la fusion `/entities` + `/stats/entities` par `entity_id`, le regroupement par type, le filtre « Indisponibles », la recherche sur nom et identifiant.
- [x] `EntitiesScreen` : recherche, puces, groupes « Lumières · 12 », lignes de 64 dp avec pourcentage et « 60 jours » à droite.

### V3-8 : Détail d'une entité

- [x] Test d'abord pour les libellés (« depuis 11:04 · il y a 3 h », « Aujourd'hui, depuis 11:04 », « 5 déc., de 02:10 à 13:30 ») et la traduction des raisons de fin.
- [x] `EntityDetailScreen` : bannière avec puce d'identifiant, carte « Disponibilité sur 60 jours », carte « Dernières coupures », carte « Attributs » (trois lignes de la maquette puis les autres, triées). Cas 404 : « Entité introuvable ».

### V3-9 : Réglages et vérification finale

- [x] `SettingsScreen` : champs existants + bloc « Apparence » en premier (carte Thème, sélecteur à trois boutons Système, Clair, Sombre avec coche sur le choix actif) branché sur `ThemePrefs`.
- [x] Comparer chaque écran à sa planche de la maquette, en clair puis en sombre ; sans émulateur, les valeurs du code sont comparées à la maquette et les contrôles sur téléphone (390 dp) sont listés, avec chaque écart connu, dans `doc/superpowers/verification-v3.md`.
- [x] Rechercher dans le dépôt qu'aucun jeton, adresse privée ou topic ntfy n'est écrit (`git grep`).
- [x] Mettre à jour spécification, plan et modèles de données si quoi que ce soit a changé pendant la réalisation. Ne rien merger ni pousser sans demander.
