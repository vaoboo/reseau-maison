# Application Android V3.1 : plan de correction

> **Pour les agents :** sous-skill requis : superpowers:executing-plans (ou superpowers:subagent-driven-development). Les étapes utilisent des cases à cocher (`- [ ]`).

**But :** corriger les écarts E1 à E4 relevés au test complet du 11 décembre 2026 (`doc/superpowers/verification-v3.md`, section « Test complet sur le Galaxy S25 »).

**Architecture :** corrections dans l'application seule. L'agent, son API et la base ne changent pas. La logique pure (`EntityModel.kt`) se corrige test d'abord ; la position de la liste se corrige dans les écrans Compose et se vérifie sur le téléphone.

**Technique :** Kotlin, Jetpack Compose, Material 3, JUnit 4 (tests existants dans `app/src/test/java/fr/maison/reseau/`).

**Spec :** `doc/superpowers/specs/app-v3-design.md` (section « Entités » et « Détail d'une entité ») ; modèle de données : `doc/superpowers/specs/2026-12-10-statistiques-modele-de-donnees.md` (règle sur `unknown`).

## Contraintes globales

- Ne fais ni merge ni push sans demander.
- Ne copie jamais `config.toml`, un jeton, l'adresse privée de l'agent ni le topic ntfy, ni dans le code, ni dans un commit, ni dans un message.
- Aucune nouvelle dépendance.
- L'application reste en lecture seule.
- Une tâche = un commit ; logique pure : test d'abord.
- Chaque commit met à jour, si le comportement change, la spec `app-v3-design.md` et ce plan (cocher les cases). Les modèles de données ne changent pas dans cette version : le dire dans la spec plutôt que les toucher.
- Couleurs uniquement depuis `LocalAppColors`.
- Version finale : `versionName` « 3.1 », `versionCode` 4.
- Branche `feat/app-v3.1`, créée depuis la tête de `feat/app-v3` (commit du compte rendu et de ce plan) dans un nouveau worktree `.worktrees/app-v3.1`. Le worktree a `ui-captures/` et `ui_preview.png` dans `.gitignore`.
- Commandes depuis `android/` : `.\gradlew.bat testDebugUnitTest`, `.\gradlew.bat assembleDebug`.

## Points d'attention pour la revue

1. Une entité à l'état `unknown` mais avec une coupure ouverte côté agent (`currently_down` vrai) reste indisponible : c'est l'agent qui décide. Test dans V3.1-1.
2. Une entité `unavailable` sans statistiques (`availabilityPct` nul) reste indisponible et s'affiche « — ». Test dans V3.1-1.
3. Un domaine sans libellé français se range à son nom technique parmi les libellés français, sans « (x) » répété. Test dans V3.1-2.
4. Retour du Détail avec une recherche ou un filtre actif : la recherche, le filtre et la position sont conservés. Vérification sur le téléphone dans V3.1-3.
5. Ouvrir l'onglet Entités depuis un autre onglet : la liste repart en haut (nouvelle ouverture, rechargement). Vérification sur le téléphone dans V3.1-3.

## Fichiers modifiés

Chemins sous `android/app/src/main/java/fr/maison/reseau/` sauf mention contraire.

| Fichier | Changement | Tâche |
| --- | --- | --- |
| `EntityModel.kt` | `isUnavailable` sans `unknown` ; « Inconnu » ; libellés de domaines ; tri des groupes par libellé | V3.1-1, V3.1-2 |
| `app/src/test/.../EntityModelTest.kt` | tests ci-dessous | V3.1-1, V3.1-2 |
| `ui/EntitiesScreen.kt` | état de liste reçu en paramètre ; retour en haut au changement de filtre ou de recherche | V3.1-3 |
| `ui/MainNav.kt` | état de liste conservé tant qu'on reste dans Entités ou Détail | V3.1-3 |
| `android/app/build.gradle.kts` | version 3.1 (4) | V3.1-4 |
| `doc/superpowers/specs/app-v3-design.md`, `doc/superpowers/verification-v3.md`, ce plan | documentation | toutes |

## Tâches

### V3.1-1 : l'état `unknown` n'est pas une panne (E4)

**Fichiers :** `EntityModel.kt`, `EntityModelTest.kt`, spec.

**Interfaces :**
- Produit : `fun isUnavailable(r: EntityRow): Boolean` = `r.currentlyDown || r.entity.state == "unavailable"` ; `entityStateText(e)` renvoie « Inconnu » pour l'état `unknown`.

- [x] **Étape 1 : écrire les tests qui échouent.** Dans `EntityModelTest` :
  - Renommer `unavailable_filter_keeps_unavailable_unknown_or_currently_down_and_matches_chip_count` en `unavailable_filter_keeps_unavailable_or_currently_down_and_matches_chip_count` ; sa dernière assertion devient `assertEquals(0, filterRows(unknown, EntityFilter.Unavailable, "").size)` et `assertEquals(0, unavailableCount(unknown))`.
  - `unknown_with_open_outage_stays_unavailable` : `EntityRow(e("button.x", state = "unknown"), 100.0, currentlyDown = true)` → `isUnavailable` vrai.
  - `unavailable_without_stats_stays_unavailable` : `mergeAvailability(listOf(e("switch.y", state = "unavailable")), emptyList())` → `isUnavailable` vrai et `availabilityPct` nul.
  - `unknown_state_reads_inconnu` : `entityStateText(e("button.x", state = "unknown")) == "Inconnu"` ; et `rowStateText` d'une ligne `unknown` sans coupure renvoie « Inconnu » (pas « Indisponible depuis … »).
- [x] **Étape 2 : lancer** `.\gradlew.bat testDebugUnitTest` → les quatre tests échouent.
- [x] **Étape 3 : corriger** `isUnavailable` et `entityStateText` (première ligne : `if (e.state == "unknown") return "Inconnu"`). Le Détail en profite sans changement : sa bannière devient verte avec le titre « Inconnu ».
- [x] **Étape 4 : lancer** `.\gradlew.bat testDebugUnitTest` → tout passe.
- [x] **Étape 5 : spec.** Section Entités : « Une entité est indisponible quand son état est `unavailable` ou quand l'agent a une coupure ouverte ; l'état `unknown` s'affiche « Inconnu », pastille bleue, et n'est pas compté dans « Indisponibles » (même règle que le modèle de données). »
- [x] **Étape 6 : commit** `fix(app): V3.1-1 l'état unknown n'est pas une panne`.

### V3.1-2 : libellés français des types (E3)

**Fichiers :** `EntityModel.kt`, `EntityModelTest.kt`, spec.

**Interfaces :**
- Consomme : `fold(s)` (privée, même fichier).
- Produit : `domainLabel(domain)` et `typeLabel(domain)` inchangés en signature ; `typeLabel` d'un domaine sans libellé renvoie le domaine seul ; `groupRowsByDomain(rows)` renvoie une `Map` dont l'ordre d'itération suit `fold(domainLabel(domain))`, puis le domaine.

Domaines ajoutés (libellé de groupe / libellé de type) :

| Domaine | Groupe | Type |
| --- | --- | --- |
| ai_task | Tâches IA | Tâche IA |
| alarm_control_panel | Alarmes | Alarme |
| assist_satellite | Satellites vocaux | Satellite vocal |
| button | Boutons | Bouton |
| calendar | Calendriers | Calendrier |
| camera | Caméras | Caméra |
| conversation | Assistants vocaux | Assistant vocal |
| date / time / datetime | Dates / Heures / Dates et heures | Date / Heure / Date et heure |
| device_tracker | Localisation | Traceur |
| event | Événements | Événement |
| fan | Ventilateurs | Ventilateur |
| humidifier | Humidificateurs | Humidificateur |
| image | Images | Image |
| input_boolean / input_button / input_datetime / input_number / input_select / input_text | Interrupteurs virtuels / Boutons virtuels / Dates virtuelles / Nombres virtuels / Listes virtuelles / Textes virtuels | Interrupteur virtuel / Bouton virtuel / Date virtuelle / Nombre virtuel / Liste virtuelle / Texte virtuel |
| lawn_mower | Tondeuses | Tondeuse |
| lock | Serrures | Serrure |
| notify | Notifications | Notification |
| number | Réglages numériques | Réglage numérique |
| person | Personnes | Personne |
| remote | Télécommandes | Télécommande |
| scene | Scènes | Scène |
| script | Scripts | Script |
| select | Listes de choix | Liste de choix |
| siren | Sirènes | Sirène |
| stt / tts / wake_word | Reconnaissance vocale / Synthèse vocale / Mots d'activation | Reconnaissance vocale / Synthèse vocale / Mot d'activation |
| sun | Soleil | Soleil |
| tag | Étiquettes NFC | Étiquette NFC |
| text | Textes | Texte |
| todo | Listes de tâches | Liste de tâches |
| update | Mises à jour | Mise à jour |
| vacuum | Aspirateurs | Aspirateur |
| valve | Vannes | Vanne |
| water_heater | Chauffe-eau | Chauffe-eau |
| weather | Météo | Météo |
| zone | Zones | Zone |

- [x] **Étape 1 : écrire les tests qui échouent.**
  - `new_domains_have_french_labels` : `domainLabel("ai_task") == "Tâches IA"`, `domainLabel("alarm_control_panel") == "Alarmes"`, `typeLabel("alarm_control_panel") == "Alarme (alarm_control_panel)"`, `typeLabel("camera") == "Caméra (camera)"`.
  - `unknown_domain_type_label_is_not_repeated` : `typeLabel("custom_domain") == "custom_domain"` ; `domainLabel("custom_domain") == "custom_domain"` (déjà testé, garder).
  - `groups_are_sorted_by_displayed_label` : lignes des domaines `switch`, `alarm_control_panel`, `ai_task`, `light`, `custom_domain`, `automation` → clés dans l'ordre `alarm_control_panel` (Alarmes), `automation` (Automatisations), `custom_domain`, `light` (Lumières), `switch` (Prises), `ai_task` (Tâches IA).
  - Adapter `groups_use_french_labels_with_counts_and_sorted_names` si son ordre suppose le tri par domaine.
- [x] **Étape 2 : lancer** les tests → échec.
- [x] **Étape 3 : implémenter.** Compléter `DOMAIN_LABELS` et `TYPE_LABELS` avec le tableau ; `typeLabel` = `TYPE_LABELS[domain]?.let { "$it ($domain)" } ?: domain` ; `groupRowsByDomain` trie les entrées par `fold(domainLabel(key))` puis `key` et rend une `LinkedHashMap` (le tri des lignes dans un groupe ne change pas). Les puces gardent leur ordre par fréquence.
- [x] **Étape 4 : lancer** les tests → tout passe.
- [x] **Étape 5 : spec.** Section Entités : groupes rangés par libellé affiché ; un type sans libellé français garde son nom technique. Section Détail : un type sans libellé français s'affiche avec le domaine seul.
- [x] **Étape 6 : commit** `fix(app): V3.1-2 libellés français des types et tri des groupes`.

### V3.1-3 : position de la liste des entités (E1, E2)

**Fichiers :** `ui/MainNav.kt`, `ui/EntitiesScreen.kt`, spec.

**Interfaces :**
- Produit : `EntitiesScreen(viewModel, opening, listState: LazyListState, onOpenEntity, onOpenSettings)`.

Pas de logique pure : vérification sur le téléphone.

- [x] **Étape 1 :** dans `MainNav`, branche `Screen.Entities, Screen.Detail`, créer `val listState = rememberLazyListState()` avant le `if`, et le passer à `EntitiesScreen`. Cette branche reste composée pendant le Détail, donc la position survit à l'aller-retour ; elle est recréée quand on vient d'un autre onglet (liste en haut, comme le rechargement à chaque ouverture).
- [x] **Étape 2 :** dans `EntitiesScreen.DataContent`, utiliser `listState` dans la `LazyColumn`. Au clic sur une puce et à chaque changement du texte de recherche, appeler `setFilter` / `setQuery` puis `scope.launch { listState.scrollToItem(0) }` (avec `rememberCoroutineScope()`). Ne pas utiliser de `LaunchedEffect(filter, query)`, qui ramènerait aussi la liste en haut au retour du Détail.
- [x] **Étape 3 : construire et installer** (bloc « Déployer et relancer » de `CLAUDE.md`).
- [x] **Étape 4 : vérifier sur le téléphone.** (a) Faire défiler Entités, ouvrir une ligne, Retour : même première ligne visible qu'avant. (b) Faire défiler, toucher « Indisponibles » : la liste commence par un en-tête de groupe. (c) Saisir une recherche, ouvrir une ligne, Retour : recherche et position conservées. (d) Faire défiler, aller sur Accueil puis Entités : liste en haut. (e) `adb logcat -d -s AndroidRuntime:E` vide.
- [x] **Étape 5 : spec.** Section Entités : « Le retour du Détail garde la position de la liste ; un changement de puce ou de recherche ramène la liste en haut. »
- [x] **Étape 6 : commit** `fix(app): V3.1-3 position de la liste des entités`.

### V3.1-4 : version 3.1 et test complet

**Fichiers :** `android/app/build.gradle.kts`, `doc/superpowers/verification-v3.md`, spec, ce plan.

- [x] **Étape 1 :** `versionName = "3.1"`, `versionCode = 4`. Spec : version 3.1 (versionCode 4), et une section « Changements de la V3.1 » qui reprend E1 à E4 et précise que les modèles de données ne changent pas.
- [x] **Étape 2 :** `.\gradlew.bat testDebugUnitTest assembleDebug` → BUILD SUCCESSFUL.
- [x] **Étape 3 (réduite à la demande de l'utilisateur : écran Entités et Détail seulement, thème clair) :** test complet de `CLAUDE.md` (clair puis sombre, captures `v31-<thème>-<écran>`), avec en plus les vérifications (a) à (e) de V3.1-3 et une entité `unknown` (ligne « Inconnu », absente du filtre « Indisponibles »). Réglages doit afficher « 3.1 ». Remettre `adb shell cmd uimode night auto` à la fin.
- [x] **Étape 4 :** ajouter dans `verification-v3.md` le tableau « Écran · thème » de la V3.1, cocher ce plan.
- [x] **Étape 5 :** `git grep` sur les motifs d'adresse privée et de jeton : rien de nouveau. Vérifier que `ui-captures/` n'est pas suivi.
- [x] **Étape 6 : commit** `chore(app): V3.1-4 version 3.1 et vérification`. Ne pas merger ni pousser sans demander.

## Hors plan (à décider plus tard)

- Échelle du graphique de vitesse (moyennes par jour) et « Maximum » (mesure brute) qui ne parlent pas de la même chose.
- Bouton pour effacer la recherche.
- Écart de début de coupure pour les entités déjà en panne au démarrage de l'historique (bannière : heure de Home Assistant ; coupure : début de l'historique de l'agent).
- `CLAUDE.md` (non versionné, dossier principal) : version à passer à 3.1 ; outils de test `Tap-Text` (somme de chaînes) et `Shot` (PNG corrompu sous PowerShell 5.1) à corriger.
