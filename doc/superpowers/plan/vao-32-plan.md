# Plan d'exécution - VAO-32 « Noms d'entités et d'appareils : décoder les entités HTML »

> Source : VAO-32 (Linear, Low, Bug). Branche `vaoboo/vao-32-noms-html` depuis `origin/main` (`84f334a`).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Où décoder | **Dans l'application**, à l'affichage et à la recherche : l'agent garde les valeurs brutes de Home Assistant (les autres clients et les rapprochements par nom ne changent pas) |
| Entités décodées | `&quot;` `&amp;` `&#39;` `&lt;` `&gt;` `&nbsp;` et les formes numériques `&#NN;` / `&#xHH;` |
| Double décodage | Interdit : `&amp;quot;` doit donner `&quot;`, pas `"` (décoder `&amp;` en dernier) |
| Application | Nom de l'entité, nom de l'appareil (en-têtes de groupes), Détail, et index de recherche |
| Tests | TDD strict : fonction pure testée d'abord, nouveau fichier de test |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : décodage pur (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/EntityModel.kt`, test `android/app/src/test/java/fr/maison/reseau/HtmlTextTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class HtmlTextTest {
    @Test fun decodesTheCommonEntities() {
        assertEquals("50\" QLED Bureau", decodeHtmlEntities("50&quot; QLED Bureau"))
        assertEquals("Sonos & Cie <salon>", decodeHtmlEntities("Sonos &amp; Cie &lt;salon&gt;"))
        assertEquals("Lampe d'été", decodeHtmlEntities("Lampe d&#39;été"))
    }

    @Test fun decodesNumericForms() {
        assertEquals("A\"B", decodeHtmlEntities("A&#34;B"))
        assertEquals("A\"B", decodeHtmlEntities("A&#x22;B"))
    }

    @Test fun neverDecodesTwice() {
        assertEquals("&quot;", decodeHtmlEntities("&amp;quot;"))
    }

    @Test fun leavesPlainNamesAlone() {
        assertEquals("Salon", decodeHtmlEntities("Salon"))
        assertEquals("&inconnu;", decodeHtmlEntities("&inconnu;"))
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.HtmlTextTest"` → ÉCHEC.
- [x] Étape 3 : implémenter `decodeHtmlEntities(value: String): String` : remplacer d'abord les formes numériques (`&#(\d+);`, `&#x([0-9a-fA-F]+);`), puis les entités nommées, `&amp;` en dernier.
- [x] Étape 4 : vert, commit `VAO-32 : decode les entites HTML des noms`.

## 3. Task 2 : appliquer à l'affichage et à la recherche

**Fichiers :** `EntityModel.kt` (`displayName`, en-têtes de groupes, `searchIndex`), `ui/EntityDetailScreen.kt` si le titre y est construit à part, spec `app-v3-design.md` (§Entités, §Détail), ce plan.

- [x] Étape 1 : décoder dans `displayName(entity)`, dans le nom d'appareil des en-têtes de groupe et dans le titre du Détail.
- [x] Étape 2 : `searchIndex` indexe le nom décodé (chercher « 50" » trouve « 50&quot; »).
- [x] Étape 3 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-32 : noms decodes dans la liste, les en-tetes et le detail`.
- [x] Étape 4 : spec et plan.

## 4. Critères d'acceptation (du ticket)

- [x] Une fonction pure décode les entités HTML courantes, testée d'abord.
- [x] Elle s'applique au nom de l'entité et au nom de l'appareil, dans la liste, les en-têtes et le Détail.
- [x] La recherche trouve « 50" » comme « 50&quot; ».
- [x] Les noms sans entité HTML ne changent pas.

## 5. Risques

- Ne pas décoder deux fois (`&amp;quot;`).
- La recherche utilise un index normalisé : décoder avant la normalisation, sinon « 50&quot; » reste introuvable.
- Ne pas toucher aux noms techniques (entity_id, device_id) : seul l'affichage est décodé.
