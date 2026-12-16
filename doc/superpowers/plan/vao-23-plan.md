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

> Écart sur l'étape 2, résolu par la suite (section 6) : `/stats/box` n'exposait que `avg`, `min` et `max` de `speeds.summary`, sans horodatage du pic. Le contrôleur a demandé de l'ajouter de bout en bout : `max_at` côté agent, lu et affiché par l'application.

## 4. Critères d'acceptation (du ticket)

- [x] La ligne de chiffres dit qu'il s'agit des mesures brutes.
- [x] La moyenne et le maximum journaliers correspondent aux points de la courbe.
- [x] Le pic brut est horodaté (`max_at`, voir section 6).
- [x] Calcul testé d'abord.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3 : rien de coupé.
- [x] Spec et plan mis à jour.

## 5. Risques

- Les libellés s'allongent (« Points tracés (moyennes journalières) · moyenne … ») : vérifier la coupure en police 1,3, ne pas casser la carte.
- Ne pas confondre les unités : les valeurs journalières et brutes sont en Mb/s.

## 6. Suite (décision du contrôleur) : horodatage du pic de bout en bout

- [x] Agent : `max_at` dans `speeds.summary` (`sampled_at` du pic descendant, premier échantillon à égalité, `null` sans mesure). NOUVEAU test `agent/tests/test_stats_max_at.py` d'abord (2 échecs `KeyError: 'max_at'`), puis vert ; suite complète 384 tests verts, sans modification des tests existants. Commit `VAO-23 : max_at du pic descendant dans /stats/box`.
- [x] Application : `SpeedSummary.maxAt` optionnel (null par défaut, agent ancien compris) ; fonction pure `peakAtLabel` (`Format.kt`) testée d'abord dans NOUVEAU `PeakAtLabelTest` (rouge par compilation, puis vert), affichée sous « Pic instantané ».
- [x] Docs : spec §Statistiques, modèle de données (V3.8, VAO-23) et ce plan.
- Note d'environnement : `agent/.venv/Scripts/python.exe` absent de ce worktree ; tests lancés avec un venv d'un autre worktree et `PYTHONPATH` sur `agent/src` de ce worktree (aucune modification du dépôt).
