# Plan d'exécution — VAO-20 « Tablette : sélecteur et KPI moins étirés, panneau vide plus utile »

> Source : VAO-20 (Linear, In Progress), revue UI/UX du 11/12/2026 (2e passe), proposition 10 (VAO-15).
> Spec : `doc/superpowers/specs/app-v3-design.md`, section « Changements de la V3.5 », VAO-20 (déjà présente).
> Reprise le 16/12/2026 dans ce dépôt (il fait foi, décision du 13/12) : VAO-20-1 et VAO-20-2 avaient été faits dans le clone `reseau-maison-opencode` (48daf05, 041a74c) et n'y sont pas reportés tels quels ; ce plan les remplace. Le plan `app-v3.5.md` d'origine n'existe plus sur cette ligne.
> Branche : `vaoboo/vao-20-tablette-selecteur-de-periode-et-cartes-de-kpi`, depuis `948f8e4`.
> En Expanded (tablette en paysage), le sélecteur de période prend toute la largeur (trois segments très larges) et le panneau droit d'Entités, sans sélection, n'affiche qu'un texte. Les cartes KPI de l'Accueil mesurent déjà environ 320 dp en Expanded grâce aux deux colonnes de la V3.3 (revue V3.7, 16/12) : le critère est figé par une borne explicite. Le S25 (Compact) ne change pas. Aucun modèle de données ne change, aucune nouvelle dépendance.

## Tâches (une tâche = un commit, tests d'abord pour la logique pure)

### VAO-20-1 : plan et spec
**Durée estimée :** 15 min
**Fichiers :** ce plan, `doc/superpowers/specs/app-v3-design.md` (déjà à jour).
- [x] Spec VAO-20 présente (sélecteur/KPI bornés à 320 dp en Expanded, panneau droit vide enrichi). Aucun modèle de données ne change.
- [x] Ce plan dédié (l'ancien plan `app-v3.5.md` n'existe plus sur cette ligne).

### VAO-20-2 : résumé du panneau « Choisis une entité »
**Durée estimée :** 20 min
**Fichiers :** `EntityModel.kt`, nouveau test `PickSummaryTest.kt`.
**Interface :** `data class PickSummary(val filtered: Int, val unavailable: Int)`, `fun pickEntitySummary(rows: List<EntityRow>, filter: EntityFilter, query: String, index: Map<String, String> = searchIndex(rows), chips: List<TypeChip> = typeChips(rows)): PickSummary`. Le résumé porte sur la liste affichée (même filtre + recherche que la liste) et donne le nombre d'indisponibles parmi ces entités.
- [ ] Test d'abord : total sans filtre/recherche ; suit le filtre/recherche ; compte les indisponibles du sous-ensemble ; liste vide.
- [ ] Implémenter.
- [ ] Tests et build.

### VAO-20-3 : écran Statistiques, écran Accueil et panneau droit
**Durée estimée :** 45 min
**Fichiers :** `ui/StatsScreen.kt`, `ui/HomeScreen.kt`, `ui/MainNav.kt` (`PickEntityPane`), `res/values/strings.xml`.
- [ ] Sélecteur de période : en Expanded, largeur bornée à 320 dp alignée à gauche ; en Compact/Medium, rendu inchangé (toute la largeur comme avant).
- [ ] Cartes de KPI (Accueil) : en Expanded, les deux cartes bornées à 320 dp (déjà le cas par les deux colonnes V3.3 ; borne explicite) ; en Compact/Medium, rendu inchangé.
- [ ] Panneau droit vide (`PickEntityPane`) : icône, « Choisis une entité », ligne « N entités · M indisponibles » (N/M suivent les puces et la recherche, via `pickEntitySummary`), bouton « Voir les indisponibles » (zone tactile >= 48 dp) qui coche le filtre Indisponibles sans type. Le panneau reçoit le résumé et un callback depuis `MainNav` (état lu sur le `EntityListViewModel` déjà composé).
- [ ] Textes dans `strings.xml`, couleurs du thème, aucune couleur en dur, pas d'alpha sur un texte.
- [ ] Aperçus Compose clair/sombre à 1,0 et 1,3 (R5) du panneau vide.
- [ ] Tests et build.

### VAO-20-4 : build final et Linear
**Durée estimée :** 15 min
- [ ] `.\gradlew.bat testDebugUnitTest assembleDebug` vert. Commentaire Linear « [Dev] Terminé » (commits, build, fichiers, écarts au plan). Rendu au testeur (parcours tablette/S25, captures) ; le passage en In Review est celui du testeur.
