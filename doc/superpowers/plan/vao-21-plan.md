# Plan d'exécution - VAO-21 « Réglages : afficher le jeton à la demande et dire ce qui n'est pas encore enregistré »

> Source : VAO-21 (Linear, Low, Improvement), analyse BA du ticket. Branche `vaoboo/vao-21-reglages-jeton` depuis `origin/main`.

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Œil du jeton | Bouton 48 dp dans le champ du jeton, « Afficher le jeton » / « Masquer le jeton » (TalkBack), masqué par défaut et à chaque ouverture de l'écran |
| Mention | « Modifications non enregistrées » près du titre de la carte Connexion quand l'adresse ou le jeton diffèrent des valeurs enregistrées ; « Enregistrer » la retire |
| Confirmation | « Réglages enregistrés » à côté du bouton Enregistrer (et non plus en bas de carte), toujours visible quand le clavier est ouvert |
| Icône œil | Dessinée dans `AppIcons` (aucune dépendance `material-icons-extended`) |
| Sécurité | Le jeton n'est jamais journalisé, ni copié, ni collé dans un ticket ou une capture ; les captures de Réglages ne sont jamais jointes |
| Tests | TDD strict : fonction pure de comparaison testée d'abord, dans un nouveau fichier de test |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : comparaison brouillon/enregistré (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/Settings.kt`, test `android/app/src/test/java/fr/maison/reseau/SettingsChangedTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class SettingsChangedTest {
    @Test fun nothingChangedWhenBothMatch() {
        assertFalse(settingsChanged("http://a", "tok", "http://a", "tok"))
    }

    @Test fun addressOrTokenChangeIsDetected() {
        assertTrue(settingsChanged("http://b", "tok", "http://a", "tok"))
        assertTrue(settingsChanged("http://a", "autre", "http://a", "tok"))
    }

    @Test fun trimmingDoesNotCountAsAChange() {
        assertFalse(settingsChanged(" http://a ", "tok ", "http://a", "tok"))
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.SettingsChangedTest"` → ÉCHEC.
- [x] Étape 3 : implémenter dans `Settings.kt` :

```kotlin
/** Vrai quand l'adresse ou le jeton saisis diffèrent des valeurs enregistrées (espaces ignorés). */
fun settingsChanged(draftUrl: String, draftToken: String, savedUrl: String, savedToken: String): Boolean =
    draftUrl.trim() != savedUrl.trim() || draftToken.trim() != savedToken.trim()
```

- [x] Étape 4 : vert, commit `VAO-21 : comparaison modifie/enregistre des reglages`.

## 3. Task 2 : œil, mention et confirmation

**Fichiers :** `ui/SettingsScreen.kt`, `ui/Icons.kt` (`AppIcons`), `res/values/strings.xml`, spec `app-v3-design.md` (§Réglages), ce plan.

- [x] Étape 1 : `AppIcons.Eye` et `AppIcons.EyeOff` dessinés comme les icônes existantes (même style, aucune dépendance).
- [x] Étape 2 : champ du jeton : `var tokenVisible by rememberSaveable { mutableStateOf(false) }` (faux à chaque ouverture), `PasswordVisualTransformation` quand masqué, bouton œil 48 dp avec `contentDescription` « Afficher le jeton »/« Masquer le jeton ».
- [x] Étape 3 : mention « Modifications non enregistrées » près du titre de la carte quand `settingsChanged(...)` est vrai ; la confirmation « Réglages enregistrés » s'affiche à côté du bouton Enregistrer, au-dessus du clavier (et disparaît au premier changement).
- [x] Étape 4 : chaînes dans `strings.xml`.
- [x] Étape 5 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-21 : oeil du jeton, mention non enregistre et confirmation visible`.
- [x] Étape 6 : spec §Réglages et plan.

## 4. Critères d'acceptation (du ticket)

- [ ] Jeton masqué à l'ouverture ; l'œil l'affiche puis le masque ; TalkBack lit l'action.
- [ ] Modifier l'adresse ou le jeton affiche la mention ; « Enregistrer » la retire.
- [ ] La confirmation reste visible avec le clavier ouvert.
- [ ] Comparaison modifié/enregistré testée d'abord (fonction pure).
- [ ] Jeton jamais journalisé ni copié ; captures de Réglages jamais jointes.
- [ ] Tablette (600 dp au plus) et S25, clair et sombre.
- [ ] Spec et plan mis à jour.

## 5. Risques

- Le jeton est un secret : ne jamais l'afficher dans un log, un dump ou une capture ; le test sur appareil se fait sans capture d'écran de Réglages.
- L'œil doit se réinitialiser (masqué) à chaque ouverture de l'écran, pas seulement au lancement de l'app.
