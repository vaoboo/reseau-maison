# Plan d'exécution - VAO-22 « Accueil : expliquer les « — » des KPI et rendre les deux cartes cliquables »

> Source : VAO-22 (Linear, Low, Improvement), analyse BA du ticket. Branche `vaoboo/vao-22-cartes-kpi` depuis `origin/main` (`731e9e1`).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Légende d'état | Sous le chiffre : « Statistiques indisponibles » quand `/stats` a échoué, « En attente de l'agent » pendant le chargement, rien quand les données sont présentes |
| Carte cliquable | Toute la carte ouvre Statistiques (comme la ligne Freebox), avec l'affordance de la ligne Freebox (chevron) |
| TalkBack | Description fusionnée : « <titre>, <valeur>, <état> » (état omis s'il n'y en a pas) |
| Test d'abord | Choix du texte d'état = fonction pure testée avant le code, nouveau fichier de test |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : texte d'état pur (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/KpiCaptionModel.kt` (petit fichier voisin de `HomeScreen.kt`, qui fait plus de 550 lignes) + test `android/app/src/test/java/fr/maison/reseau/ui/KpiStateTest.kt` (nouveau, dans le paquet `fr.maison.reseau.ui` pour suivre le code testé).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class KpiStateTest {
    @Test fun dataHasNoCaption() {
        assertNull(kpiCaption(StatsUiState.Data(...)))
    }

    @Test fun unavailableExplainsTheDash() {
        assertEquals(KpiCaption.Unavailable, kpiCaption(StatsUiState.Unavailable))
    }

    @Test fun loadingSaysItIsWaiting() {
        assertEquals(KpiCaption.Waiting, kpiCaption(StatsUiState.Loading))
    }
}
```

(adapté au constructeur réel de `StatsUiState.Data` : `Data(period, components, box)` ; deux cas ajoutés pour `Unreachable` et `Unauthorized`.)

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.ui.KpiStateTest"` → ÉCHEC (référence `kpiCaption` introuvable).
- [x] Étape 3 : implémenter :

```kotlin
/** Légende d'état sous un KPI (VAO-22) : nulle quand les statistiques sont là. */
enum class KpiCaption { Unavailable, Waiting }

fun kpiCaption(state: StatsUiState): KpiCaption? = when (state) {
    is StatsUiState.Data -> null
    StatsUiState.Unavailable -> KpiCaption.Unavailable
    StatsUiState.Loading -> KpiCaption.Waiting
    else -> KpiCaption.Unavailable
}
```

- [x] Étape 4 : vert, commit `VAO-22 : legende d etat des KPI (donnees presentes ou non)` (`beb0d97`, sans `tok:` : aucun compteur de tokens réel disponible dans la session).

## 3. Task 2 : cartes cliquables, légende et TalkBack

**Fichiers :** `ui/HomeScreen.kt`, `res/values/strings.xml`, spec `app-v3-design.md` (§Accueil), ce plan. `ui/MainNav.kt` n'a pas changé : `onOpenStats` était déjà passé à `HomeScreen`, il remonte maintenant à `HomeSummary`.

- [x] Étape 1 : chaînes : `home_kpi_stats_unavailable` = « Statistiques indisponibles », `home_kpi_waiting` = « En attente de l'agent ». Pas de ressource `home_kpi_a11y` : la phrase est construite par la fonction pure `kpiCardDescription` (séparateur « , », non traduisible), testée d'abord dans `KpiCardA11yTest` (nouveau).
- [x] Étape 2 : `StatCard` : légende sous le chiffre via `kpiCaption` (masquée quand les chiffres sont présents), chevron comme la ligne Freebox, `Modifier.clip(...).clickable(onClick = onOpenStats)` sur toute la carte, `clearAndSetSemantics { contentDescription = ... }` sur le contenu avec titre, valeur et état.
- [x] Étape 3 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-22 : cartes KPI cliquables, legende et description TalkBack`.
- [x] Étape 4 : spec §Accueil et plan.

## 4. Critères d'acceptation (du ticket)

- [x] `/stats` en échec : les deux cartes montrent « — » et la légende d'état.
- [x] Toucher une carte ouvre Statistiques (code) ; à confirmer sur l'appareil.
- [x] TalkBack annonce titre, valeur et état en une phrase (description fusionnée) ; à confirmer sur l'appareil.
- [x] Données présentes : aucun changement visuel, aucune légende parasite.
- [x] Choix du texte d'état testé d'abord.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3 : rien de coupé (testeur).
- [x] Spec et plan mis à jour.

## 5. Risques

- Ne pas ajouter de légende quand les données sont présentes (critère explicite).
- La description fusionnée ne doit pas doubler les textes déjà lus par TalkBack (`clearAndSetSemantics` si nécessaire).
- La carte cliquable ne doit pas capturer les gestes de défilement vertical (le `Accueil` défile) : un simple `clickable` suffit.
