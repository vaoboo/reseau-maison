# Plan d'exécution - VAO-29 « Entités : entité sans nom, identifiant coupé à la fin »

> Source : VAO-29 (Linear, Low, Bug), analyse BA du ticket. Branche `vaoboo/vao-29-identifiant-milieu` depuis `origin/main`.

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Ligne sans nom | Quand le titre affiché est l'`entity_id` (aucun nom Home Assistant), la ligne le coupe **au milieu** (`TextOverflow.MiddleEllipsis`, paramètre `titleMiddleEllipsis` déjà présent dans `ListRow`), pour garder début et fin de l'identifiant |
| Domaine | **Conservé** dans la ligne (pas de retrait du domaine) : l'identifiant complet reste lisible au milieu, et le Détail garde de toute façon l'identifiant complet ; retirer le domaine changerait le sens du texte affiché sans gain démontré |
| Entités nommées | Inchangées (un nom long garde sa coupure à la fin, conforme à VAO-8/R1) |
| Tests | TDD strict : la règle « nom ou identifiant » est une fonction pure testée d'abord, nouveau fichier de test |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : règle pure (test d'abord)

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/EntityModel.kt`, test `android/app/src/test/java/fr/maison/reseau/RowTitleEllipsisTest.kt` (nouveau).

- [x] Étape 1 : écrire le test qui échoue :

```kotlin
class RowTitleEllipsisTest {
    @Test fun anUnnamedEntityCutsItsIdentifierInTheMiddle() {
        assertTrue(cutTitleInTheMiddle(Entity("device_tracker.dp_2_1_t…", null, "device_tracker", "off", null)))
    }

    @Test fun aNamedEntityKeepsTheEndEllipsis() {
        assertFalse(cutTitleInTheMiddle(Entity("sensor.x", "(msg100) - Do Not Disturb", "sensor", "on", null)))
    }
}
```

- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest --tests "fr.maison.reseau.RowTitleEllipsisTest"` → ÉCHEC.
- [x] Étape 3 : implémenter dans `EntityModel.kt` :

```kotlin
/** R1 (VAO-29) : le titre est l'identifiant quand l'entité n'a pas de nom - la coupure va au milieu. */
fun cutTitleInTheMiddle(entity: Entity): Boolean = entity.friendlyName.isNullOrBlank()
```

(adapter au constructeur réel d'`Entity` et au nom réel du champ.)

- [x] Étape 4 : vert, commit `VAO-29 : identifiant d entite sans nom coupe au milieu` (`1ffffc3`).

## 3. Task 2 : brancher la ligne

**Fichiers :** `ui/EntitiesScreen.kt` (`EntityRow`), spec `app-v3-design.md` (§Entités point 5), ce plan.

- [x] Étape 1 : dans la ligne d'entité, `titleMiddleEllipsis = cutTitleInTheMiddle(r.entity)`.
- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest assembleDebug` vert ; commit `VAO-29 : la ligne d entite sans nom montre debut et fin de l identifiant`.
- [x] Étape 3 : spec et plan.

## 4. Critères d'acceptation (du ticket)

- [ ] Une entité sans nom montre le début et la fin de son identifiant, police 1,0 et 1,3.
- [ ] Les entités nommées ne changent pas.
- [ ] Test unitaire du choix « nom ou identifiant » ; spec §Entités point 5 mise à jour.

## 5. Risques

- Ne pas confondre avec la ligne d'homonyme (déjà coupée au milieu) : la règle ne vise que le titre de la ligne.
- Le Détail garde l'identifiant complet : ne rien y changer.
