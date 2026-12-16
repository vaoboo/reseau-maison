# Plan d'exécution - VAO-23 « Statistiques : rattacher les trois chiffres du trafic à la courbe tracée »

> Source : VAO-23 (Linear, Low, Improvement), analyse BA du ticket. Branche `vaoboo/vao-23-chiffres-trafic` depuis `origin/main` (`84f334a`).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Ligne de chiffres | Titrée « Sur les mesures brutes » (avec l'intervalle de sondage si l'API le fournit, sinon sans N) : Moyenne / Minimum / Pic instantané horodaté |
| Au-dessus de la courbe | Moyenne et maximum des points journaliers tracés, étiquetés « Points tracés (moyennes journalières) » |
| Pic instantané | Conservé, avec son horodatage |
| Calculs | Fonctions pures testées d'abord (moyenne et maximum d'une liste de points, null si vide) |
| Données | `speeds.summary` et `speeds.daily` de `/stats/box` - aucun changement d'API |
| Tests | TDD strict : nouveau fichier de test |

## 2. Task 1 : calculs purs (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/StatsModel.kt` (ou `ui/ChartGeometry.kt` si les helpers de courbe y vivent déjà), test `android/app/src/test/java/fr/maison/reseau/DailyPointsSummaryTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class DailyPointsSummaryTest {
    @Test fun meanAndMaxOfTheDrawnPoints() {
        val summary = dailyPointsSummary(listOf(10.0, 20.0, 30.0))
        assertEquals(20.0, summary!!.mean, 0.001)
        assertEquals(30.0, summary.max, 0.001)
    }

    @Test fun noPointNoSummary() {
        assertNull(dailyPointsSummary(emptyList()))
    }

    @Test fun onePointIsMeanAndMax() {
        val summary = dailyPointsSummary(listOf(42.0))!!
        assertEquals(42.0, summary.mean, 0.001)
        assertEquals(42.0, summary.max, 0.001)
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.DailyPointsSummaryTest"` → ÉCHEC.
- [x] Étape 3 : implémenter :

```kotlin
data class DailyPointsSummary(val mean: Double, val max: Double)

/** Moyenne et maximum des valeurs journalières tracées (null sans point). */
fun dailyPointsSummary(points: List<Double>): DailyPointsSummary? =
    if (points.isEmpty()) null else DailyPointsSummary(points.average(), points.max())
```

- [x] Étape 4 : vert, commit `VAO-23 : moyenne et maximum des points traces`.

> Écart : le test est placé dans `android/app/src/test/java/fr/maison/reseau/ui/DailyPointsSummaryTest.kt` (package `fr.maison.reseau.ui`), à côté de `ChartGeometryTest`, puisque la fonction vit dans `ui/ChartGeometry.kt` avec `dailyAverages`.

## 3. Task 2 : affichage dans Statistiques

**Fichiers :** `ui/StatsScreen.kt`, `res/values/strings.xml`, spec `app-v3-design.md` (§Statistiques), ce plan.

- [x] Étape 1 : au-dessus de la courbe, une ligne « Points tracés (moyennes journalières) : moyenne X · max Y » (chaînes dédiées), calculée avec `dailyPointsSummary`.
- [x] Étape 2 : la ligne Moyenne / Minimum / Pic instantané est titrée « Sur les mesures brutes » ; le pic garde son horodatage.
- [x] Étape 3 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-23 : chiffres bruts distincts des points traces`.
- [x] Étape 4 : spec et plan.

> Écart sur l'étape 2 : `/stats/box` n'expose que `avg`, `min` et `max` de `speeds.summary` (aucun horodatage du pic instantané), et le plan ne prévoit aucun changement d'API : le pic est conservé sous son libellé actuel, sans horodatage. À rouvrir côté agent (champ `max_at`) si l'horodatage reste voulu.

## 4. Critères d'acceptation (du ticket)

- [ ] La ligne de chiffres dit qu'il s'agit des mesures brutes.
- [ ] La moyenne et le maximum journaliers correspondent aux points de la courbe.
- [ ] Le pic brut est horodaté.
- [ ] Calcul testé d'abord.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3 : rien de coupé.
- [ ] Spec et plan mis à jour.

## 5. Risques

- Les libellés s'allongent (« Points tracés (moyennes journalières) · moyenne … ») : vérifier la coupure en police 1,3, ne pas casser la carte.
- Ne pas confondre les unités : les valeurs journalières et brutes sont en Mb/s.
