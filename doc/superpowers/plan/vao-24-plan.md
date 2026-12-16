# Plan d'exécution - VAO-24 « Entités : TalkBack et cibles tactiles »

> Source : VAO-24 (Linear, Medium, Improvement), analyse BA du ticket. Branche `vaoboo/vao-24-accessibilite-entites` depuis `origin/main` (`e17676e`).

## 1. Décisions

| Sujet | Décision |
| --- | --- |
| Nom du champ | `contentDescription = hint` (« Rechercher parmi N entités ») posé sur le `BasicTextField` : permanent, même avec du texte saisi. Le rôle « champ de saisie » est annoncé par TalkBack. |
| Touche Rechercher | `keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus() })` |
| Cibles tactiles | `Modifier.minimumInteractiveComponentSize()` (Material 3) sur `SegmentedSelector` ; correctif du 16/12/2026 : conteneur explicite `heightIn(min = 48.dp)` pour `FilterChip` (à 213 dpi le minimum arrondi donnait 63 px = 47,3 dp) : zone tactile 48 dp, dessin 40 dp inchangé |
| Rôle des puces | `SegmentedSelector` est déjà exclusif (`selectableGroup`, RadioButton) ; les puces de filtre sont multi-sélection (V3.4) : rôle Checkbox conservé et assumé |
| Tests | Aucune logique pure ici : la vérification est le build + `uiautomator dump` sur appareil (pas de test unitaire Compose dans le projet) |
| Données | Aucun changement agent/API/modèle |

## 2. Task 1 : accessibilité du champ et du clavier

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/Components.kt` (`SearchField`, l.353-386), ce plan.

- [x] Étape 1 : sur le `BasicTextField` :
  - `modifier = Modifier.weight(1f).semantics { contentDescription = hint }` ;
  - `keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focusManager.clearFocus() })`.
- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS.
- [x] Étape 3 : commit `VAO-24 : nom accessible permanent du champ de recherche et touche Rechercher`.

## 3. Task 2 : cibles tactiles de 48 dp

**Fichiers :** `android/app/src/main/java/fr/maison/reseau/ui/Components.kt` (`FilterChip` l.321+, `SegmentedSelector` l.295+), ce plan.

- [x] Étape 1 : appliquer `Modifier.minimumInteractiveComponentSize()` pour que la zone tactile atteigne 48 dp sans changer le dessin de 40 dp (placer le modificateur au bon endroit : le minimum doit envelopper le dessin, pas être écrasé par `height(40.dp)`).
- [x] Étape 2 : `.\gradlew.bat testDebugUnitTest assembleDebug` → SUCCÈS.
- [x] Étape 3 : commit `VAO-24 : cibles tactiles de 48 dp pour les puces et le sélecteur`.

## 4. Critères d'acceptation (du ticket)

- [ ] TalkBack annonce le nom du champ même avec du texte saisi (vérifié sur appareil).
- [ ] « Rechercher » ferme le clavier (vérifié sur appareil).
- [ ] Zones tactiles d'au moins 48 dp (`uiautomator dump`).
- [ ] Aucune régression visuelle des puces et du sélecteur.
- [ ] S25 et tablette, clair et sombre, police 1,0 et 1,3.
- [ ] Spec (§Entités) et plan mis à jour.

## 5. Risques

- `minimumInteractiveComponentSize` peut agrandir la rangée de puces et décaler la mise en page : vérifier les captures après déploiement (aucune régression visuelle exigée).
- Le champ garde son texte d'aide visuel qui disparaît à la saisie : seule l'annonce TalkBack devient permanente.

## 6. Correctif après test appareil (16/12/2026)

Sur la tablette (213 dpi), `uiautomator dump` mesurait la puce à 63 px = 47,3 dp : `minimumInteractiveComponentSize` arrondit sous 48 dp réels. `FilterChip` utilise maintenant un conteneur explicite `Modifier.heightIn(min = 48.dp)` (sélection sur ce conteneur, dessin de 40 dp centré), soit 64 px = 48,1 dp à 213 dpi. Le sélecteur était déjà bon (64 px).
