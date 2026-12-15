---
name: tests-appareils
description: Déployer et tester l'application VaoHome sur le Galaxy S25 et la Galaxy Tab S6 Lite (adb, captures, parcours de tous les écrans, critères UI, compte rendu). À lire avant tout test ou déploiement sur appareil.
---

Les règles de `CLAUDE.md` (règles absolues, environnement de build et de test) s'appliquent.

## Déployer et relancer
Quand je demande de tester, déployer ou vérifier l'interface, exécute dans l'ordre et arrête-toi à la première erreur :

```powershell
adb devices
$S = "<série de l'appareil>"
.\gradlew.bat testDebugUnitTest assembleDebug
adb -s $S install -r app\build\outputs\apk\debug\app-debug.apk
adb -s $S shell am force-stop fr.maison.reseau
adb -s $S shell monkey -p fr.maison.reseau -c android.intent.category.LAUNCHER 1
Start-Sleep -Seconds 3
```
Avec les deux appareils, installe et relance sur chacun (une série après l'autre).

Ne fais jamais `adb shell pm clear fr.maison.reseau` sans me le demander : il efface l'adresse de l'agent et le jeton que j'ai saisis.

## Outils de test (à coller dans la session PowerShell)
```powershell
New-Item -ItemType Directory -Force ui-captures | Out-Null
# $S : série de l'appareil testé (adb devices), à définir avant de charger ces fonctions.
function Shot($name) { Start-Sleep -Seconds 1; adb -s $S shell screencap -p /sdcard/shot.png | Out-Null; adb -s $S pull /sdcard/shot.png "ui-captures\$name.png" | Out-Null }
function Dump { adb -s $S shell uiautomator dump /sdcard/ui.xml | Out-Null; [xml](adb -s $S exec-out cat /sdcard/ui.xml) }
function Tap-Text($text) {
  $n = (Dump).SelectNodes("//node") | Where-Object { $_.text -eq $text -or $_.'content-desc' -eq $text } | Select-Object -First 1
  if (-not $n) { Write-Host "INTROUVABLE : $text"; return $false }
  $b = $n.bounds -replace '\]\[', ',' -replace '[\[\]]', '' ; $p = $b -split ','
  adb -s $S shell input tap ([int](([int]$p[0] + [int]$p[2]) / 2)) ([int](([int]$p[1] + [int]$p[3]) / 2)); Start-Sleep -Seconds 1; return $true
}
function Has-Text($text) { [bool]((Dump).SelectNodes("//node") | Where-Object { $_.text -like "*$text*" -or $_.'content-desc' -like "*$text*" }) }
```
On repère un bouton par son texte ou sa description d'accessibilité, jamais par des coordonnées écrites en dur.
L'état PowerShell ne persiste pas d'une commande à l'autre : enregistre ces fonctions dans un script du dossier temporaire de la session et charge-le (`. <script>.ps1`) au début de chaque commande. `Shot` passe par `adb pull`, car PowerShell 5.1 abîme les octets d'un `exec-out` envoyé dans un pipe.
Sur l'écran Réglages, n'affiche pas les textes de l'écran (`Dump`) : ils contiennent l'adresse de l'agent. Si le téléphone est verrouillé, arrête-toi et demande-moi de le déverrouiller.
Retour système : `adb -s $S shell input keyevent 4`. Défilement : `adb -s $S shell input swipe 540 1700 540 700 300` sur le téléphone, `adb -s $S shell input swipe 1000 1000 1000 400 300` sur la tablette en paysage.

## Test complet de tous les écrans
Quand je demande « teste tous les écrans » (ou « test complet »), fais ce parcours deux fois : d'abord en thème clair, puis en thème sombre. Pour changer de thème : l'application doit être sur « Système » dans Réglages, puis `adb shell cmd uimode night no` (clair) ou `adb shell cmd uimode night yes` (sombre). À la fin, remets `adb shell cmd uimode night auto`.

Pour chaque écran : capture avec `Shot "<theme>-<écran>"`, ouvre l'image avec l'outil de lecture d'image, compare avec la maquette et la spec, et note chaque écart. Vérifie aussi `adb logcat -d -s AndroidRuntime:E` : aucune erreur ni plantage.

1. **Accueil** (onglet Accueil, ouvert au lancement)
   - Barre du haut : titre « VaoHome », boutons « Actualiser » et « Plus d'options », pas d'engrenage.
   - Bannière d'état arrondie avec l'icône, le titre (« Tout est en ligne » si tout va bien), « N composants · mis à jour à HH:MM » et la pastille « VPN actif » (ou « Réseau local » sur le Wi-Fi de la maison) à l'intérieur.
   - Deux cartes : « Disponibilité de la box » (« sur 30 jours ») et « Trafic moyen » (« descendant, 7 jours »).
   - Section « Composants » : une seule carte de 4 lignes (Freebox, Home Assistant, Appareils Tapo, Agent sur le PC) avec pastille d'état à droite.
   - Appuie sur « Actualiser » : l'heure de mise à jour change, pas de plantage.
2. **Menu Plus d'options** : appuie sur « Plus d'options », le menu propose « Réglages ». Capture-le.
3. **Réglages** (via le menu) : bouton retour, carte « Apparence » avec le sélecteur Système / Clair / Sombre (coche sur le choix actif), carte « Ma box » (ligne « Offre Freebox » qui ouvre un panneau de choix), carte « Connexion à l'agent » avec le jeton masqué et le bouton « Tester la connexion » (résultat « Agent joint, jeton accepté »), carte « À propos » avec la version de `android/app/build.gradle.kts`. Appuie sur « Sombre » puis « Clair » puis « Système » : le thème change aussitôt à chaque fois. Ferme et relance l'application : le choix est conservé. Retour système, puis retour à l'Accueil.
4. **Statistiques** (onglet « Statistiques »)
   - Titre, sélecteur « 7 jours / 30 jours / 60 jours » (60 par défaut, coche sur le choix actif). Appuie sur chacun : les cartes se rechargent.
   - Carte « Trafic descendant » : pastille « % disponible » et note « mesuré sur N j sur P » si la couverture est partielle, graphique en aire avec dates sous l'axe (ou le message « Courbe affichée à partir de 7 jours mesurés » s'il y a trop peu de jours), Moyenne / Minimum / Pic instantané, « Débit de la ligne » et, si une offre est choisie dans Réglages, la comparaison « Ligne : X sur Y annoncés ».
   - Carte « Disponibilité, jour par jour » : une bande de barres par composant, pourcentage et note de coupures.
   - Touche une bande de jours : un panneau liste les jours avec coupure.
   - Carte « À surveiller (N jours) » : lignes avec coupures et pourcentage ; une ligne ouvre le Détail, le retour revient à Statistiques ; « Voir tout » ouvre Entités sur « Indisponibles ».
   - Fais défiler jusqu'en bas : rien n'est coupé par la barre de navigation.
5. **Entités** (onglet « Entités »)
   - Champ de recherche « Rechercher parmi N entités », puces « Toutes », « Indisponibles · N », puis les types.
   - Groupes avec en-tête « Type · N », lignes avec nom, état, et à droite le pourcentage au-dessus de « 60 jours ».
   - Saisis un mot dans la recherche : la liste se filtre ; efface-le. Appuie sur « Indisponibles » puis « Toutes ».
6. **Détail d'une entité** (appuie sur une ligne ; si possible une entité indisponible, sinon la première)
   - Pas de barre de navigation du bas, flèche « Retour ».
   - Bannière d'état avec l'identifiant de l'entité, carte « Disponibilité sur 60 jours » avec 60 barres, carte « Dernières coupures », carte « Attributs » (Nom, Type, Dernier changement en premier).
   - Fais défiler. Retour système : on revient à la liste, à la même position.
7. **Barre de navigation** : passe d'un onglet à l'autre dans les deux sens ; l'onglet actif a sa pastille de couleur ; le retour système depuis un onglet ne plante pas.
8. **Icône** : va sur l'écran d'accueil du téléphone (`adb shell input keyevent 3`), capture-le, vérifie l'icône B (façade de maison, dégradé turquoise vers bleu) et le nom « Réseau maison ».
9. **États d'erreur** (seulement si je dis que le VPN ou l'agent est coupé) : bannière « Impossible de joindre l'agent », pastille « VPN inactif », messages d'erreur avec bouton « Réessayer » dans Statistiques.

## Test de la tablette (paysage, V3.3)
Même parcours que le test complet, clair puis sombre, sur la tablette en paysage (si la rotation automatique est coupée, force le paysage avec `adb -s $S shell settings put system user_rotation 1`, puis remets la valeur d'origine à la fin). Captures `Shot "tab-<theme>-<écran>"`. En plus :
- Rail de navigation à gauche (80 dp, pastille de l'onglet actif), pas de barre du bas ; rail et contenu dans les marges système (barre d'état, barre des tâches ou gestes One UI).
- Accueil en deux colonnes (bannière et deux cartes à gauche, « Composants » à droite) ; Statistiques en deux colonnes (« Trafic descendant » à gauche, « Disponibilité, jour par jour » et « À surveiller » à droite), barres de jours sur toute la largeur de leur carte, dates sous l'axe.
- Entités : liste à gauche, « Choisis une entité » à droite ; toucher une ligne affiche le Détail à droite (sans flèche « Retour ») et met la ligne en évidence ; le retour système ferme d'abord le détail, puis revient à l'Accueil. « À surveiller » ouvre le Détail en plein écran, le retour revient à Statistiques à la même position.
- Réglages centré (600 dp au plus) ; panneaux (jours, Tapo, offre Freebox) non étirés.
- Une rotation paysage, portrait, puis paysage : pas de plantage, même écran, même entité choisie.
L'adresse de l'agent et le jeton sont saisis par moi dans Réglages sur la tablette ; ne les copie jamais.

## Critères d'analyse UI/UX (à chaque capture)
- Marges système : rien sous la barre d'état ni sous la barre de gestes (One UI), contenu bien dans les `WindowInsets`.
- Zones tactiles d'au moins 48 dp ; textes jamais coupés ni superposés ; pas de défilement horizontal involontaire (sauf les puces de filtre).
- Contraste suffisant dans les deux thèmes (texte principal au moins 4,5 pour 1) ; les couleurs viennent des jetons du thème, aucune couleur écrite dans un écran.
- Respect de la maquette : libellés, ordre des blocs, rayons (cartes 24, bannières 28), tailles de lignes (68, 64, 56 dp), police Roboto.

## Compte rendu
À la fin d'un test complet, écris dans `doc/superpowers/verification-v3.md` un tableau « écran × appareil × thème » avec OK ou l'écart constaté (et le nom de la capture), puis résume-le-moi en quelques lignes. Ne corrige les écarts dans les fichiers `@Composable` que si je te le demande, puis relance le cycle pour vérifier.
