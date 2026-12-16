# Plan d'exécution - VAO-25 « Entités et Détail : pourcentage de disponibilité pas seulement en couleur »

> Source : VAO-25 (Linear, Medium, Improvement), analyse BA du ticket. Branche `vaoboo/vao-25-pourcentage-qualifie` depuis `origin/main` (`e17676e`).
> Exécution du 16/12/2026 : tâches 1 et 2 faites (commits VAO-25 sur la branche), `testDebugUnitTest` et `assembleDebug` verts. Reste à vérifier sur appareil : S25 et tablette, clair/sombre, police 1,0 et 1,3, TalkBack (voir commentaires [Dev] de VAO-25).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Qualificatif | Court, après le pourcentage : « 99,4 % · fiable », « 96,1 % · à surveiller », « 71,0 % · faible » |
| Seuils | Identiques à `pctColor` : ≥ 99 fiable, ≥ 95 à surveiller, sinon faible (`Thresholds.GOOD`/`WARN`) ; pourcentage inconnu (`null`) : aucun qualificatif |
| Légende | Une ligne sous l'en-tête de liste : « ≥ 99 % fiable · ≥ 95 % à surveiller · sinon faible » |
| Détail | Même couleur par seuil dans l'en-tête + qualificatif |
| TalkBack | « disponibilité 99,4 pour cent, fiable » sur la zone du pourcentage (liste et détail) |
| Ligne choisie (tablette) | Le qualificatif suit l'encre de la ligne (règles VAO-10), rien ne change pour le fond sélectionné |
| Tests | TDD strict : nouveau fichier de test ; les tests suivis restent intacts |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : qualificatif pur (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/Thresholds.kt`, test `android/app/src/test/java/fr/maison/reseau/AvailabilityQualifierTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class AvailabilityQualifierTest {
    @Test fun sameThresholdsAsTheColour() {
        assertEquals(AvailabilityQualifier.Reliable, availabilityQualifier(99.0))
        assertEquals(AvailabilityQualifier.Watch, availabilityQualifier(98.9))
        assertEquals(AvailabilityQualifier.Watch, availabilityQualifier(95.0))
        assertEquals(AvailabilityQualifier.Weak, availabilityQualifier(94.9))
        assertNull(availabilityQualifier(null))
    }

    @Test fun everyLevelHasItsQualifier() {
        assertEquals(Thresholds.level(99.4), Thresholds.Level.Good)
        assertEquals(AvailabilityQualifier.Reliable, availabilityQualifier(99.4))
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.AvailabilityQualifierTest"` → ÉCHEC (qualificatif absent).
- [x] Étape 3 : implémenter dans `Thresholds.kt` :

```kotlin
/** Qualificatif court de la disponibilité, mêmes seuils que [pctColor] (VAO-25). */
enum class AvailabilityQualifier { Reliable, Watch, Weak }

fun availabilityQualifier(pct: Double?): AvailabilityQualifier? = when (Thresholds.level(pct)) {
    Thresholds.Level.Good -> AvailabilityQualifier.Reliable
    Thresholds.Level.Warn -> AvailabilityQualifier.Watch
    Thresholds.Level.Bad -> AvailabilityQualifier.Weak
    Thresholds.Level.Unknown -> null
}
```

- [x] Étape 4 : test vert, puis commit `VAO-25 : qualificatif de disponibilite (meme seuils que la couleur)`.

## 3. Task 2 : affichage, légende et TalkBack

**Fichiers :** `ui/EntitiesScreen.kt`, `ui/EntityDetailScreen.kt`, `res/values/strings.xml`, spec `app-v3-design.md` (§Entités, §Détail), ce plan.

- [x] Étape 1 : chaînes :
  - `entities_pct_reliable` = « fiable », `entities_pct_watch` = « à surveiller », `entities_pct_weak` = « faible » ;
  - `entities_pct_legend` = « ≥ 99 % fiable · ≥ 95 % à surveiller · sinon faible » ;
  - `entities_pct_a11y` = « disponibilité %1$s pour cent, %2$s ».
- [x] Étape 2 : liste (`EntitiesScreen.kt`, ligne d'entité) : `formatPct(pct)` suivi de ` · <qualificatif>` quand il existe, même encre que le pourcentage ; `Modifier.semantics { contentDescription = a11y }` sur la colonne du pourcentage.
- [x] Étape 3 : légende d'une ligne sous l'en-tête de liste (petite police, `onSurfaceVariant`), visible quand la liste a des lignes.
- [x] Étape 4 : Détail (`EntityDetailScreen.kt`) : le pourcentage de l'en-tête prend `pctColor(pct)` et le qualificatif, avec la même description TalkBack.
- [x] Étape 5 : `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS ; commit `VAO-25 : qualificatif visible, legende et annonce TalkBack`.

## 4. Critères d'acceptation (du ticket)

- [ ] Le qualificatif est visible dans la liste et le Détail.
- [ ] La légende des seuils est affichée.
- [ ] TalkBack énonce valeur et qualificatif.
- [x] Fonction pure testée d'abord (mêmes seuils que `pctColor`).
- [ ] La ligne choisie sur tablette garde les encres de VAO-10.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3 : rien de coupé.
- [x] Spec et plan mis à jour.

## 5. Risques

- Textes plus longs (« 99,4 % · à surveiller ») : vérifier qu'ils ne sont pas coupés en police 1,3, dans la colonne du pourcentage comme dans l'en-tête du Détail.
- La légende prend une ligne de plus au-dessus de la liste : ne pas laisser la liste passer sous la barre de navigation.
