# Plan d'exécution - VAO-19 « "Voir tout" de À surveiller ouvre la liste annoncée »

> Source : VAO-19 (Linear, Medium, Improvement), option **(a)** validée par l'utilisateur : nouvelle puce « Avec coupures · N », « Voir tout » l'ouvre.
> Branche `vaoboo/vao-19-voir-tout-avec-coupures` depuis `origin/main` (`e17676e`).

## 1. Décisions (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Puce | « Avec coupures · N » dans la famille disponibilité (après Disponibles), N = entités `outage_count >= 1` |
| « Voir tout » | Ouvre Entités sur cette puce ; libellé déjà en place (`stats_watch_all` = « Voir les %1$d entités avec coupure ») |
| Ordre | Même ordre que la carte À surveiller (disponibilité croissante) : la liste Entités trie déjà ainsi |
| Données | Aucun changement agent/API/modèle : `outage_count` existe dans `/stats/entities` (`StatsModel.kt:67`) |
| Tests | TDD strict : nouveau fichier de test, les tests suivis (`EntityModelTest.kt`) restent intacts |

## 2. Ce qui existe déjà

- `EntityListViewModel` charge `/entities` et `/stats/entities` en parallèle et les fusionne (`mergeAvailability`, `EntityModel.kt:318-325`) - mais `EntityRow` ne garde pas `outageCount`.
- `Availability { All, Unavailable, Available }` (`EntityModel.kt:158`), `EntityFilter.WithOutage` n'est qu'un alias d'`Unavailable` (`EntityModel.kt:171`).
- La chaîne `entities_chip_with_outage` existe déjà (`strings.xml:46`) mais n'est affichée nulle part.
- `EntitiesScreen(..., filterOnOpening: EntityFilter = OPENING_FILTER, ...)` (`EntitiesScreen.kt:106`) : la plomberie pour ouvrir sur un filtre donné existe.
- `MainNav` appelle `StatsScreen(...)` **sans** `onSeeWatchAll` (défaut `{}`), donc « Voir tout » ne fait rien (`StatsScreen.kt:81`).
- `AvailabilityCounts(unavailable, available)` (`EntityModel.kt:388`) et `availabilityCounts` (`EntityModel.kt:391`).

## 3. Task 1 : logique pure (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/EntityModel.kt`, test `android/app/src/test/java/fr/maison/reseau/EntityWithOutageTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class EntityWithOutageTest {
    private fun row(id: String, outages: Int, domain: String = "cover") = EntityRow(
        Entity(id, id, domain, "on", null), availabilityPct = 99.0, currentlyDown = false, outageCount = outages,
    )

    @Test fun mergeCarriesTheOutageCount() {
        val merged = mergeAvailability(
            listOf(Entity("cover.a", "Volet", "cover", "on", null)),
            listOf(EntityStats("cover.a", outageCount = 3)),
        )
        assertEquals(3, merged.single().outageCount)
    }

    @Test fun withOutageKeepsOnlyEntitiesWithAtLeastOneOutage() {
        val rows = listOf(row("cover.a", 1), row("cover.b", 0))
        val kept = filterRows(rows, EntityFilter(Availability.WithOutage), "")
        assertEquals(listOf("cover.a"), kept.map { it.entity.entityId })
    }

    @Test fun countsFollowTheTypeChip() {
        val rows = listOf(row("cover.a", 2), row("cover.b", 0), row("light.c", 1, "light"))
        assertEquals(1, availabilityCounts(rows, "cover").withOutage)
        assertEquals(2, availabilityCounts(rows, null).withOutage)
    }

    @Test fun filterRowsCombinesWithOutageAndType() {
        val rows = listOf(row("cover.a", 2), row("cover.b", 0), row("light.c", 1, "light"))
        val kept = filterRows(rows, EntityFilter(Availability.WithOutage, "cover"), "")
        assertEquals(listOf("cover.a"), kept.map { it.entity.entityId })
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.EntityWithOutageTest"` → ÉCHEC (paramètre `outageCount` inconnu, `Availability.WithOutage` absent).
- [x] Étape 3 : implémenter :
  - `EntityRow(entity, availabilityPct, currentlyDown, outageCount: Int = 0)` - le défaut garde les constructions existantes valides.
  - `mergeAvailability` : `EntityRow(e, s?.availabilityPct, s?.currentlyDown ?: false, s?.outageCount ?: 0)`.
  - `Availability { All, Unavailable, Available, WithOutage }` ; `matchesAvailability` : `Availability.WithOutage -> r.outageCount >= 1` (fonction renommée en interne si besoin, sans casser l'existant).
  - `EntityFilter.WithOutage = EntityFilter(Availability.WithOutage)`.
  - `AvailabilityCounts(unavailable, available, withOutage: Int = 0)` ; `availabilityCounts` compte `withOutage` sur les lignes du type courant.
  - `emptyListMessage` : `WithOutage` sans recherche → `NoMatch`.
- [x] Étape 4 : test vert, `.\gradlew.bat testDebugUnitTest`, commit `VAO-19 : puce Avec coupures dans le modele d entites`.

## 4. Task 2 : puce affichée et « Voir tout » branché

**Fichiers :** `ui/EntitiesScreen.kt`, `ui/MainNav.kt`, `doc/superpowers/specs/app-v3-design.md`, ce plan.

- [x] Étape 1 : `ChipsRow` (`EntitiesScreen.kt:207-234`) : après la puce « Disponibles », ajouter
  `FilterChip(stringResource(R.string.entities_chip_with_outage, counts.withOutage), filter.availability == Availability.WithOutage, { onFilter(filter.toggleAvailability(Availability.WithOutage)) })`.
- [x] Étape 2 : `MainNav.kt` :
  - `var entitiesOpeningFilter by remember { mutableStateOf(OPENING_FILTER) }` ;
  - `fun go(target: Screen, openingFilter: EntityFilter = OPENING_FILTER)` : quand on entre dans Entities depuis un autre écran, `entitiesOpeningFilter = openingFilter` avant `entitiesOpening++` ;
  - `EntitiesScreen(..., filterOnOpening = entitiesOpeningFilter, ...)` ;
  - `StatsScreen(..., onSeeWatchAll = { go(Screen.Entities, EntityFilter.WithOutage) })`.
- [x] Étape 3 : spec `app-v3-design.md` : à §Statistiques et §Entités, noter la puce « Avec coupures · N » et que « Voir tout » l'ouvre ; aucun modèle de données ne change.
- [x] Étape 4 : `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS ; commit `VAO-19 : Voir tout ouvre la liste Avec coupures`.

## 5. Critères d'acceptation (du ticket)

- [x] La puce « Avec coupures · N » compte les entités `outage_count >= 1`, dans le même ordre que la carte.
- [ ] « Voir tout » ouvre cette puce et le compteur égale le nombre de lignes de la carte.
- [x] Logique pure testée d'abord.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3 (après déploiement).
- [x] Spec, plan et modèle mis à jour.

## 6. Risques

- **Conflit avec VAO-30** : la nouvelle puce décale l'index de défilement (`typeChipIndex` compte 4 puces fixes aujourd'hui, 5 après cette tâche). Si les deux PR fusionnent, `EntityChipScrollTest` (suivi par git) devra être ajusté : exception TDD à valider par l'utilisateur au moment du merge, ou paramètre `fixedChips` ajouté à la fonction. À trancher au merge, pas ici.
- Sans `/stats/entities` (ancien agent), `outageCount` vaut 0 : la puce affiche 0 et la liste est vide - même comportement que la carte À surveiller, qui ne s'affiche pas sans statistiques.

## 7. Suite (décisions du leader après la première livraison)

- **Compteur du lien** : « Voir les N entités avec coupure » affiche le total réel (`watchTotalCount` dans `StatsModel.kt`, non plafonné aux 5 lignes de la carte) ; `StatsUiState.Data.watchTotal` le porte et `StatsScreen` l'utilise. Test `StatsWatchTotalTest`.
- **Ordre** : le groupement par appareil d'Entités est conservé ; « même ordre que la carte » se lit « même ensemble d'entités », pas même tri (note ajoutée à la spec).

## 8. Écart VAO-73 (liste HA, source de vérité)

Constat appareil (tablette et S25) : lien 321, puce « Avec coupures » 275. 46 entités de l'historique de statistiques n'existent plus dans `/entities` (renommées ou supprimées).

- [x] `watchTotalCount(stats, knownIds)` : seules les entités présentes dans la liste HA sont comptées ; `knownIds = null` (liste illisible ou agent plus ancien) garde l'ancien total de l'historique.
- [x] `StatsSource.entityIds()` (défaut `null` pour les fakes existants), implémenté par `AgentApi` sur `/entities` ; `StatsViewModel` le charge en parallèle du rafraîchissement des statistiques.
- [x] Les lignes de la carte « À surveiller » restent celles de l'historique (aucun filtrage de `watchList`).
- [x] Test `StatsWatchTotalHaListTest` : croisement liste HA + historique (entité disparue non comptée), parité lien/puce sur les mêmes données, repli sans liste HA, total du ViewModel. Suite complète verte.
