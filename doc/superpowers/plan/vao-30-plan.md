# Plan d'exécution - VAO-30 « Entités : puce de type cochée hors de l'écran et séparateur des familles peu visible »

> Source : VAO-30 (Linear, Medium, Improvement), analyse BA du ticket. Branche `vaoboo/vao-30-puce-type-visible` depuis `origin/main` (`e17676e`).

## 1. Décisions (ne pas les rediscuter)

| Sujet | Décision |
| --- | --- |
| Puce cochée | La rangée de puces défile automatiquement vers la puce de type cochée : à la sélection et à chaque reconstruction de l'écran (donc au retour du Détail) |
| Défilement | `LazyRow` + `rememberLazyListState` + `animateScrollToItem` (aucune nouvelle dépendance) |
| Séparateur | Jeton `outline` au lieu d'`outlineCard` (contraste Material), jamais une couleur en dur ; l'espacement 8 dp de chaque côté est déjà celui de la rangée (`Arrangement.spacedBy(8.dp)`) |
| Zones tactiles | Inchangées (VAO-24 s'en occupe) |
| Données | Aucun changement agent/API/modèle de données |
| Tests | TDD strict : nouveau fichier de test, `EntityModelTest.kt` intouchable |

## 2. Task 1 : index de défilement pur

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/EntityModel.kt`, test `android/app/src/test/java/fr/maison/reseau/EntityChipScrollTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class EntityChipScrollTest {
    private val chips = listOf(TypeChip("cover", "Volets"), TypeChip("light", "Lumières"))

    @Test fun noCheckedTypeScrollsNowhere() {
        assertNull(typeChipIndex(null, chips))
    }

    @Test fun checkedTypeFollowsTheFixedChipsAndTheDivider() {
        // Toutes, Indisponibles, Disponibles, séparateur, puis les puces de type
        assertEquals(5, typeChipIndex("light", chips))
    }

    @Test fun unknownTypeScrollsNowhere() {
        assertNull(typeChipIndex("switch", chips))
    }

    @Test fun noTypeChipsScrollsNowhere() {
        assertNull(typeChipIndex("cover", emptyList()))
    }
}
```

- [x] Étape 2 : `\.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.EntityChipScrollTest"` → ÉCHEC (fonction absente).
- [x] Étape 3 : implémenter dans `EntityModel.kt` :

```kotlin
/** Position de la puce de type cochée dans la rangée (après Toutes, 2 disponibilités et le séparateur). */
fun typeChipIndex(type: String?, chips: List<TypeChip>): Int? {
    if (type == null) return null
    val index = chips.indexOfFirst { it.type == type }
    return if (index < 0) null else index + 4
}
```

- [x] Étape 4 : test vert, puis commit `VAO-30 : index de défilement de la puce de type cochée`.

## 3. Task 2 : rangée défilante et séparateur lisible

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/EntitiesScreen.kt`, ce plan (cases cochées).

- [x] Étape 1 : remplacer la `Row` à `horizontalScroll` (l.209-233) par une `LazyRow` :

```kotlin
val state = rememberLazyListState()
LaunchedEffect(filter.type, chips) {
    typeChipIndex(filter.type, chips)?.let { state.animateScrollToItem(it) }
}
LazyRow(
    state = state,
    Modifier.padding(top = 12.dp),
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    item { FilterChip(...) }  // Toutes, Indisponibles, Disponibles : mêmes puces, mêmes actions
    if (chips.isNotEmpty()) item { Box(Modifier.width(1.dp).height(24.dp).background(c.outline)) }
    items(chips.size) { i -> FilterChip(chips[i].label, filter.type == chips[i].type, { onFilter(filter.toggleType(chips[i].type)) }) }
}
```

  Remplacer l'ancienne copie du commentaire « outlineCard » (l.204) par « outline ».
- [x] Étape 2 : `\.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS.
- [x] Étape 3 : commit `VAO-30 : la puce de type cochée reste visible et le séparateur se voit`.

## 4. Critères d'acceptation (du ticket)

- [ ] Une puce de type cochée est toujours visible, y compris au retour du Détail (S25 et tablette, police 1,0 et 1,3).
- [x] Le séparateur se voit en clair et en sombre ; aucune couleur écrite dans l'écran.
- [x] Les zones tactiles des puces restent inchangées.
