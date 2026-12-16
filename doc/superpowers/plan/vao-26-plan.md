# Plan d'exécution - VAO-26 « Statistiques, Entités, Détail : une seule période 7/30/60 partout »

> Source : VAO-26 (Linear, Medium, Improvement). Branche `vaoboo/vao-26-periode-unique` depuis `origin/main` (`e17676e`).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Source de la période | Un seul état dans `MainNav` (`rememberSaveable`, entier), passé aux trois ViewModels : Statistiques, Entités, Détail |
| Valeur par défaut | 60 jours, choix borné à `Thresholds.PERIODS` (7/30/60) et aux jours réellement gardés par l'agent (`keep_days` : l'application ne le connaît pas directement, elle se cale sur la valeur effective `days` renvoyée par `/stats`) |
| API | `/stats/entities?days=` et `/stats/entities/{id}?days=` reçoivent la période choisie |
| Libellés | Dynamiques : « 30 jours » (colonne de la liste), « Disponibilité sur 30 jours » (Détail), barres = nombre de jours |
| Persistance | La période survit à la rotation et au retour du Détail (`rememberSaveable`) ; 60 au lancement |
| Agent | Aucun changement |
| Tests | TDD strict : nouveau fichier de test, tests suivis intacts |

## 2. Task 1 : modèle de période pur (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/PeriodModel.kt` (nouveau), test `android/app/src/test/java/fr/maison/reseau/PeriodModelTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class PeriodModelTest {
    @Test fun defaultIsSixty() {
        assertEquals(60, DEFAULT_PERIOD)
    }

    @Test fun periodIsClampedToWhatTheAgentKeepsAndToTheKnownChoices() {
        assertEquals(7, clampPeriod(1, keepDays = 60))
        assertEquals(30, clampPeriod(30, keepDays = 60))
        assertEquals(60, clampPeriod(60, keepDays = 65))
        assertEquals(30, clampPeriod(60, keepDays = 30))  // corrigé : 60 redescend sur le plus grand choix <= keep_days
    }

    @Test fun labelFollowsTheChosenPeriod() {
        assertEquals("30 jours", periodLabel(30))
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.PeriodModelTest"` → ÉCHEC.
- [x] Étape 3 : implémenter `PeriodModel.kt` :
  - `const val DEFAULT_PERIOD = 60`
  - `fun clampPeriod(days: Int, keepDays: Int): Int` : ramène au plus grand choix de `Thresholds.PERIODS` ≤ `min(days arrondi?, keepDays)` ; un `days` inconnu retombe sur le plus grand choix autorisé.
  - `fun periodLabel(days: Int): String` : « N jours » (ressource `stats_period_days` si possible, sinon libellé construit).
- [x] Étape 4 : vert, commit `VAO-26 : modele de periode partagee (bornes et libelle)`.

## 3. Task 2 : période portée par la navigation et les ViewModels

**Fichiers :** `ui/MainNav.kt`, `StatsViewModel.kt`, `EntityListViewModel.kt`, `EntityDetailViewModel.kt`, `ApiClient.kt`, ce plan.

- [x] Étape 1 : dans `MainNav`, remplacer l'état de période du `StatsViewModel` par un `var period by rememberSaveable { mutableIntStateOf(DEFAULT_PERIOD) }` ; le sélecteur de Statistiques écrit cet état ; `StatsViewModel` reçoit la période (ou `refresh(period)`).
- [x] Étape 2 : `EntityListViewModel` reçoit la période à l'ouverture (`loadForOpening(opening, filter, days)`) et l'envoie à `api.statsEntities(days, limit)` ; `EntityDetailViewModel` la reçoit et l'envoie à `api.statsEntity(id, days)`.
- [x] Étape 3 : `ApiClient` : paramètre `days` sur `statsEntities` et `statsEntity` (défaut `DEFAULT_PERIOD` pour compatibilité).
- [x] Étape 4 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-26 : periode partagee entre Statistiques, Entites et Detail`.

## 4. Task 3 : libellés dynamiques et documentation

**Fichiers :** `ui/EntitiesScreen.kt`, `ui/EntityDetailScreen.kt`, `res/values/strings.xml`, spec `app-v3-design.md` (§Statistiques, §Entités, §Détail), modèle de données, ce plan.

- [x] Étape 1 : colonne de la liste : « N jours » au lieu de « 60 jours » ; Détail : « Disponibilité sur N jours », nombre de barres égal à la période, coupures sur la période.
- [x] Étape 2 : vérifier que le pourcentage d'une même entité est identique dans « À surveiller », la liste et le Détail pour une période donnée (même `days` envoyé aux trois appels).
- [x] Étape 3 : spec, modèle de données (paramètre `days` côté application), plan ; `.\gradlew.bat testDebugUnitTest assembleDebug` ; commit `VAO-26 : libelles de periode dynamiques et documentation`.

## 5. Critères d'acceptation (du ticket)

- [ ] 30 jours : Entités affiche « 30 jours » et les pourcentages de `/stats/entities?days=30`.
- [ ] Détail : « Disponibilité sur 30 jours », 30 barres, coupures sur 30 jours.
- [ ] Le pourcentage d'une entité est le même dans « À surveiller », la liste et le Détail.
- [ ] La période survit à la rotation et au retour du Détail ; 60 par défaut.
- [x] Logique pure testée d'abord.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3.
- [x] Spec, plan et modèle de données mis à jour.

## 6. Risques

- Trois ViewModels et plusieurs écrans partagent la période : garder une seule source (MainNav) et ne jamais dupliquer l'état.
- Le Détail peut s'ouvrir sans liste chargée : la période doit être passée aussi par ce chemin.
- Changer la période doit recharger Entités et Détail, pas seulement Statistiques.
