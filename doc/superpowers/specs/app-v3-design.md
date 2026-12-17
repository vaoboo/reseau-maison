# Application Android V3 : spécification conforme aux maquettes

Dec 10, 2026 · @Maitre Kris

## Portée et règle de référence

Cette spécification décrit l'application Android V3 : une interface identique, écran par écran, aux maquettes « Application réseau maison : maquettes de l'interface » (fichier fourni le 10 décembre 2026), avec en plus un mode clair et un mode sombre. Elle remplace la spécification v2 « Application Android v2 : conception de l'interface » là où les deux diffèrent.

La maquette fait foi : en cas de doute sur une taille, une couleur ou un libellé, on suit la maquette. Les écrans couverts sont Accueil, Statistiques, Entités, Détail d'une entité et l'icône B. La maquette ne montre ni les Réglages ni le mode sombre : ces deux points sont définis ici.

Écarts corrigés par rapport à la v2 :

| Sujet | v2 (ancienne spec) | V3 (maquette) |
| --- | --- | --- |
| Nom affiché | Réseau maison | VaoHome en barre du haut ; « Réseau maison » sous l'icône |
| Barre du haut de l'Accueil | engrenage Réglages | boutons Actualiser et Plus d'options (menu à trois points) |
| Bannière d'état | texte seul | grande bannière arrondie avec icône, « Tout est en ligne », « 3 composants · mis à jour à HH:MM » (Freebox, Home Assistant, Agent (PC) ; Tapo hors décompte depuis V3.6) et pastille « VPN actif » dedans |
| Composants | liste simple | une carte, 4 lignes, pastille « En ligne » à droite ; V3.6 : section unique « Appareils », 5 lignes dont la synthèse VAO-52 |
| Statistiques | sélecteur de mode Disponibilité | sélecteur 7 / 30 / 60 jours (la même période pour Entités et Détail depuis VAO-26), carte Vitesse descendante, carte Disponibilité jour par jour |
| Entités | liste sans pourcentage | groupes par type (par appareil Home Assistant depuis la V3.4, VAO-6), disponibilité sur la période choisie à droite de chaque ligne, recherche et filtres combinés |
| Détail d'une entité | liste complète d'attributs | bannière d'état, carte Disponibilité, carte Dernières coupures, carte Attributs à 3 lignes, pas de barre de navigation |
| Icône | non fixée | icône B, façade dessinée, dégradé turquoise vers bleu |
| Thème | clair seulement | clair, sombre ou système |

Règle de documentation : toute évolution de l'application met à jour ensemble cette spécification, le plan de réalisation et les modèles de données.

## Thème clair et sombre

L'application propose trois choix de thème : Système (par défaut, suit le téléphone), Clair, Sombre. Le choix se fait dans Réglages, ouvert depuis le menu Plus d'options de l'Accueil, et prend effet immédiatement. Il est enregistré dans les SharedPreferences de l'application (clé `theme_mode`, valeurs `system`, `light`, `dark`). Aucune donnée du thème ne va dans l'agent ni dans la base.

Les couleurs ne sont jamais écrites dans les écrans : chaque écran lit des jetons de `Theme.kt`. Les valeurs claires sont celles de la maquette. Les valeurs sombres sont des propositions à valider sur téléphone (la maquette n'en montre pas) ; elles gardent le même rôle pour chaque jeton.

| Jeton | Rôle | Clair (maquette) | Sombre (proposé) |
| --- | --- | --- | --- |
| background | fond des écrans | #F8FAFD | #131314 |
| surface | cartes | #FFFFFF | #1E1F20 |
| outlineCard | bordure de carte 1 px | #E3E8EF | #333537 |
| divider | séparateurs | #EEF1F5 | #2B2D30 |
| onSurface | texte principal | #1F1F1F | #E3E3E3 |
| onSurfaceVariant | texte secondaire | #444746 | #C4C7C5 |
| outline | contours (sélecteur, pastilles) | #747775 | #8E918F |
| primary | accent, courbe | #0B57D0 | #A8C7FA |
| onPrimary | texte et icône sur primary (boutons pleins) ; ajouté en V3.2 | #FFFFFF | #062E6F |
| primaryContainer | pastille active, aire du graphique | #D3E3FD | #0842A0 |
| onPrimaryContainer | texte et icône sur primaryContainer | #041E49 | #D3E3FD |
| navBar | fond de la barre du bas | #F0F4F9 | #1E1F20 |
| neutralChip | puces neutres, recherche, icône éteinte | #E9EEF6 | #2B2D30 |
| okContainer | bannière et pastille En ligne | #C4EED0 | #0F5223 |
| onOkContainer | texte sur okContainer | #0D3A1C | #C4EED0 |
| okBorder | bordure de la pastille VPN | #3C7A53 | #6DD58C |
| okBar | barre de jour disponible | #188038 | #6DD58C |
| errorContainer | bannière et icône indisponible | #F9DEDC | #8C1D18 |
| onErrorContainer | texte sur errorContainer | #8C1D18 | #F9DEDC |
| error | barre de jour en coupure, texte d'alerte | #B3261C | #F2B8B5 |
| warning | texte d'avertissement (pourcentage entre 95,0 et 99,0 %) ; absent de la maquette, valeurs proposées | #8A5A00 | #FDD663 |

Règles :

- Le thème sombre applique `darkColorScheme` de Material 3 avec ces valeurs ; la barre d'état et la barre de navigation système prennent la couleur de `background`, et les icônes de la barre d'état s'inversent selon le thème.
- Le schéma Material (`lightColorScheme` / `darkColorScheme`) reçoit tous les rôles utilisés par les composants standard (menu, boutons, champs, indicateur de rafraîchissement), pris dans ces jetons (V3.2) : `onBackground` = onSurface, `surfaceVariant` = neutralChip, `surfaceContainer`, `surfaceContainerLow`, `surfaceContainerHigh`, `surfaceContainerHighest` = navBar, `outlineVariant` = outlineCard, plus `primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, `background`, `surface`, `onSurface`, `onSurfaceVariant`, `outline`, `error`, `errorContainer`, `onErrorContainer`. Aucun rôle ne garde la teinte violette par défaut.
- Les couleurs dynamiques Material You ne sont pas utilisées : l'application garde sa palette bleu, vert, rouge.
- Le graphique de vitesse, les bandes de jours et les pastilles lisent uniquement ces jetons, ils changent donc de thème sans code en plus.
- L'icône de l'application ne change pas avec le thème. Une variante monochrome (icône thématique d'Android 13) est fournie en plus.
- Contraste : texte principal et fond doivent rester au moins à 4,5 pour 1 dans les deux thèmes ; la vérification se fait à l'œil sur téléphone, en clair et en sombre, pour chaque écran.

## Navigation, icône B et composants communs

**Navigation.** Trois onglets en barre du bas : Accueil, Statistiques, Entités. La barre fait 80 dp de haut, fond `navBar`. L'onglet actif a une pastille de 64 × 32 dp, rayon 16, fond `primaryContainer`, icône `onPrimaryContainer`, et son libellé en gras. Le Détail d'une entité et les Réglages s'ouvrent par-dessus, sans barre du bas, avec une flèche Retour (descriptif d'accessibilité « Retour »). Le Retour du Détail ramène à l'écran qui l'a ouvert : Entités, ou Statistiques depuis la carte « À surveiller » (V3.2). Au retour vers Statistiques, la position de défilement est conservée (V3.2-20 : l'état de défilement est gardé par la navigation) ; elle revient en haut quand Statistiques est ouvert depuis un autre écran (onglet, ligne Freebox de l'Accueil). Ouvert depuis Statistiques avant tout chargement de la liste, le Détail charge d'abord `/entities` (indicateur de progression, puis « Entité introuvable » ou l'erreur avec « Réessayer »).

**Icône B.** Icône adaptative Android sur une grille de 512 × 512, façade de la maison dessinée d'après la photo :

- Fond : carré arrondi (rayon 112), dégradé en diagonale de #12B5A5 (haut gauche) à #0B57D0 (bas droite).
- Ondes : quatre arcs blancs concentriques centrés en (389, 161), rayons 92, 156, 224 et 296, trait 10, opacités 0,22 / 0,16 / 0,11 / 0,07.
- Ombre au sol : rectangle (76, 389) de 360 × 12, couleur #06306E, opacité 0,35.
- Maison (groupe déplacé de 25,6 et réduit à 0,9) : barre de toit #26282D en (66, 146) de 380 × 20 ; mur #E3E1DC en (76, 166) de 238 × 238 ; bande rouge #B5402F en (196, 166) de 78 × 238 ; fenêtres #3A3D44 ; porte #26282D en (208, 312) de 32 × 92 ; garage #4A4E57 en (316, 308) de 94 × 96 avec lignes #6B7078.
- Pastille Wi-Fi : disque blanc en (404, 150), rayon 50, trois arcs et un point en #0B57D0.
- Nom sous l'icône : « Réseau maison ». Formes à fournir : carré arrondi, masque rond, et version monochrome pour l'icône thématique.
- Le fichier source est le groupe SVG de la planche « Icône B » de la maquette ; il est recopié tel quel en vecteur (adaptive-icon, premier plan et arrière-plan séparés, zone sûre de 66 %). Les icônes A et C ne sont pas retenues.

**Composants communs** (valeurs de la maquette, téléphone de 390 × 844 dp) :

| Composant | Valeurs |
| --- | --- |
| Police | Roboto |
| Barre du haut | 64 dp, titre 22/28 poids 400, boutons d'icône 48 dp |
| Carte | fond `surface`, bordure 1 dp `outlineCard`, rayon 24, marge latérale 16 |
| Bannière d'état | rayon 28, icône 44, titre 28/36 |
| Ligne de liste de composants | 68 dp, pastille d'icône ronde de 40 bleue |
| Ligne d'entité | 64 dp, pastille d'icône ronde de 40 |
| Ligne de coupure | 56 dp, pastille d'icône de 36 |
| Pastille d'état (En ligne) | rayon 8, icône coche, fond `okContainer` |
| Puce de filtre / sélecteur | hauteur 40, rayon 10 (filtres) ou 20 (sélecteur), contour `outline` |
| Recherche | hauteur 56, rayon 28, fond `neutralChip` |
| Bande de jours | 60 barres, hauteur 24 (coupure : 12, sans mesure : 4), `okBar`, `error` ou `outline` |

**Accessibilité TalkBack (V3.2).** Le sélecteur à segments (période, thème) est un groupe de boutons radio (`selectable`, `Role.RadioButton`) qui annonce l'option choisie ; les puces de filtre sont des cases (`Role.Checkbox`) qui annoncent « cochée » ; les onglets du bas sont des onglets (`Role.Tab`) qui annoncent « sélectionné ». Chaque bande de jours a une description calculée, par exemple « 60 jours : 57 disponibles, 2 avec coupure, 1 sans mesure » (un jour à la fois en coupure et sans mesure compte en coupure ; un nombre nul n'est pas lu). Le titre de la bannière d'Accueil est une zone annoncée poliment quand il change (Actualiser), et les en-têtes de groupe d'Entités sont des titres (`heading`). VAO-24 : les puces de filtre et les segments des sélecteurs (période, thème) ont une cible tactile d'au moins 48 dp (conteneur explicite pour les puces, `minimumInteractiveComponentSize` pour les segments), dessin inchangé.

Les icônes sont des vecteurs dessinés à la main (pas de bibliothèque d'icônes ajoutée) : coche, avertissement (triangle), cadenas, actualiser, trois points, flèche retour, maison, graphique, liste, ampoule, capteur, prise, engrenage, recherche, serveur, Wi-Fi, ordinateur, croix (Effacer, V3.2). V3.2 ajoute, au trait 1,8 : bouton rond, caméra, personne, éclair, cloche et point neutre.

Icône d'une entité (V3.2, `entityIconKind` dans `ui/EntityIcons.kt`) : lumière → ampoule ; prise (`switch`) → prise ; classe `humidity` → goutte ; ouvrants (porte, fenêtre, porte de garage, ouvrant) → porte ; `sensor` de classe `temperature` → thermomètre (le seul usage du thermomètre) ; `sensor` de classe `power` ou `energy` → éclair ; `update` → ordinateur ; `device_tracker` → Wi-Fi ; `zone` → maison ; `person` → personne ; `automation`, `script`, `scene` → engrenage ; `input_boolean` → coche ; `button`, `input_button` → bouton rond ; `camera` → caméra ; `event` → cloche ; tout le reste (dont un `sensor` sans classe) → point neutre.

## Écran Accueil

De haut en bas, comme la maquette :

1. **Barre du haut** : titre « VaoHome » à gauche ; à droite deux boutons, Actualiser (relance la lecture de l'agent) et Plus d'options (menu à trois points). Le menu contient une seule entrée pour l'instant, Réglages. Pas d'engrenage dans la barre.
2. **Bannière d'état** (rayon 28, couleur selon le niveau global) : grande icône de 44, titre, ligne de détail « 3 composants · mis à jour à 14:02 », et en bas la pastille « VPN actif » (cadenas, bordure 1 dp `okBorder`, rayon 8) à l'intérieur de la bannière. Depuis V3.6 (implémenté par VAO-53), le décompte et le niveau global ne portent que sur Freebox, Home Assistant et Agent (PC) ; Appareils Tapo et les appareils suivis restent visibles dans la carte mais n'y entrent pas.
3. **Deux cartes de chiffres côte à côte** : « Disponibilité de la box » (99,8 %, « sur 30 jours ») et « Trafic moyen » (41 Mb/s, « descendant, 7 jours » ; V3.2 : c'est la moyenne du trafic `rate_down_mbps`, pas un débit de ligne, d'où le libellé). VAO-22 : chaque carte entière ouvre Statistiques (chevron à droite du libellé, même affordance que la ligne Freebox) ; quand le chiffre manque, une légende sous celui-ci l'explique : « Statistiques indisponibles » (`/stats` en échec) ou « En attente de l'agent » (chargement), et rien quand les chiffres sont présents. TalkBack lit une phrase fusionnée « titre, valeur, état » (`kpiCardDescription`, état omis s'il n'y en a pas).
4. **Libellé de section « Appareils » (V3.6), puis une seule carte** : les quatre lignes d'infrastructure inchangées — Freebox (« Ligne 1 Gb/s · trafic 42 Mb/s ↓ » quand `/status` donne `line_down_mbps`, sinon « Trafic 42 Mb/s ↓ · 8 Mb/s ↑ », V3.2), Home Assistant (« 186 entités suivies »), Appareils Tapo (« 8 sur 8 en ligne »), Agent (PC) (« Contrôle il y a 12 s ») — puis la rangée « Scan » (V3.7, VAO-57 : inventaire réseau VAO-51, synthèse « N appareils connectés », chevron, ouvre l'écran Réseau ; auparavant carte séparée ; VAO-66 : sous-titre composé par `scanRowSubtitle` en forme courte liée « N appareils connectés · Agent : en ligne · il y a … », syntagmes à espaces insécables — synthèse comptée, état et « il y a … » insécables, aucune césure ni mot orphelin sur 2 lignes au plus en Compact/Medium/Expanded, police 1,0 et 1,3 (R1/R2/R5), synthèse réseau seule sans données agent) — puis la ligne « Suivis » ajoutée par VAO-52 (« N en ligne · K hors ligne », chevron ; VAO-86 : plus de pastille d'état sur cette ligne ; VAO-68 : quand aucun appareil n'est suivi et que l'agent est joignable, sous-titre « Aucun appareil suivi », jamais « En ligne » ; les syntagmes comptés portent des espaces insécables, R1/R2). Chaque ligne a une pastille d'icône bleue ronde et, à droite, une pastille d'état. Les lignes qui ouvrent quelque chose portent un chevron à droite de la pastille : Freebox ouvre Statistiques, Home Assistant ouvre Entités, Appareils Tapo ouvre le panneau « Appareils Tapo » ; VAO-63 : la ligne Agent (PC) ouvre Statistiques comme Freebox (quand `/status` est présent ; sans données — rangées placeholders — elle garde son comportement actuel non cliquable, comme Tapo, et un ancien agent sans composant `agent` ne l'affiche pas). VAO-52 : la ligne « Appareils suivis » ouvre l'écran des appareils groupés ; la section Meross de VAO-50 y est repliée. Il n'y a pas de bloc « Composants » séparé, pas de bloc « Appareils » séparé, pas de carte « Scan » séparée (V3.7), et jamais une ligne par appareil suivi. V3.2-17 : sur un écran de 390 dp, le nom d'une ligne reste entier (2 lignes au plus) et le sous-titre peut passer sur 2 lignes (la ligne grandit alors au-delà de 68 dp) ; la pastille d'état des lignes est compacte (marges 6 à 8 dp, icône 14). La bannière ne compte que Freebox, Home Assistant et Agent (PC) (3 composants) ; Appareils Tapo et les appareils suivis restent visibles dans la carte mais sont hors décompte et hors niveau global (implémenté par VAO-53).
5. Barre du bas, onglet Accueil actif.

États de la bannière et des pastilles :

| Niveau | Bannière | Pastille de ligne | Couleurs |
| --- | --- | --- | --- |
| Tout en ligne (les trois composants comptés) | « Tout est en ligne », icône coche | « En ligne », coche | okContainer |
| Un composant en panne | V3.6 : seul un des trois composants comptés est nommé, « Freebox indisponible », « Home Assistant indisponible » ou « Agent (PC) indisponible » ; détail « 3 composants · mis à jour à HH:MM ». Appareils Tapo n'influe pas sur le titre ni sur le décompte de la bannière | « Hors ligne », avertissement ; pour Tapo, « 1 hors ligne » quand certains appareils répondent encore, « Hors ligne » quand aucun ne répond, uniquement dans sa ligne | errorContainer |
| Plusieurs composants en panne | « 2 composants indisponibles », détail « Freebox, Agent (PC) · mis à jour à HH:MM » (espaces insécables dans chaque nom : la ligne ne se coupe qu'entre deux noms) ; seuls les trois composants comptés sont concernés | « Hors ligne » | errorContainer |
| Agent injoignable ou VPN coup? | ?? Impossible de joindre l'agent ??, ic??ne avertissement, bouton ?? Ouvrir les r?glages ?? | pastille ?? Inconnu ??, fond `neutralChip` | errorContainer sur la banni??re |
| Aucun agent configur? (adresse vide) | ?? Aucun agent configur? ??, ic??ne avertissement, bouton ?? Ouvrir les r?glages ?? | pastille ?? Inconnu ??, fond `neutralChip` | fond neutre (`neutralChip`) |

Précisions : « Aucun agent configuré » s'affiche quand l'adresse de l'agent est vide (niveau neutre, pas d'appel réseau) ; le bouton « Ouvrir les réglages » ouvre directement Réglages. « Impossible de joindre l'agent » s'affiche dès que l'agent est injoignable, quel que soit l'état du VPN, avec le même bouton « Ouvrir les réglages » (détail : « Le VPN est coupé ou l'agent est arrêté » si le VPN est inactif, sinon « Le PC ou l'agent est peut-être arrêté ») ; avec le VPN coupé mais l'agent joignable (wifi maison), la bannière suit l'état des composants. Si le dernier contrôle date de plus de 5 minutes, la bannière est neutre « Données périmées » avec le détail « Dernier contrôle à 13:51 (il y a 12 min) » (V3.2 ; « Dernier contrôle trop ancien » si aucune heure n'est lisible) et les lignes affichent « Inconnu ». Agent injoignable avec des données en cache : le détail se termine par « · dernière réponse à 13:58 » (heure `generated_at` de la dernière réponse de `/status`, V3.2). /status est relu toutes les 30 s tant que l'écran est visible ; /stats n'est lu qu'à l'ouverture, au bouton Actualiser et au tirer pour rafraîchir, avec une nouvelle tentative unique quand l'agent redevient joignable sans chiffres. Agent injoignable sans aucune donnée en cache : les trois composants comptés par la bannière (Freebox, Home Assistant, Agent (PC)) restent affichés avec la pastille « Inconnu » et « — » ; la ligne Appareils Tapo reste visible sans entrer dans le décompte. Jeton refusé : message et bouton « Ouvrir les réglages » (comme Statistiques et Entités).

**Panneau « Appareils Tapo » (V3.2).** Un appui sur la ligne Tapo ouvre un panneau du bas (`ModalBottomSheet`) : chaque appareil de la liste `offline` de `/status` (nom tiré de `/entities` si la liste des entités est déjà chargée, sinon l'identifiant) avec « Indisponible » sur fond `errorContainer`, puis une ligne « N autres en ligne » (« N en ligne » si aucun n'est hors ligne). Si la liste ne correspond pas au décompte (agent plus ancien sans `offline`, ou Home Assistant injoignable), le panneau dit « Détail non fourni par l'agent » avec « X sur Y en ligne ».

La pastille VPN affiche « VPN actif » quand Android signale un réseau de type VPN. Sans VPN (V3.2) : si l'agent répond (téléphone sur le wifi de la maison), pastille neutre « Réseau local » sur fond `neutralChip` avec une icône de maison (V3.2-17 ; le cadenas est réservé au VPN) ; le rouge « VPN inactif » sur fond `errorContainer` est réservé au cas où l'agent est aussi injoignable (`vpnPill` dans `ui/VpnPillModel.kt`).

Sources des chiffres : « mis à jour à » vient de l'heure de la dernière réponse de `/status` ; la disponibilité de la box vient de `/stats/box` sur 30 jours ; le débit moyen de `/stats/box` sur 7 jours ; les lignes de composants de `/status` (la ligne Freebox utilise les débits mesurés, la ligne Home Assistant le nombre d'entités suivies, la ligne Tapo le décompte en ligne sur total, la ligne Agent l'ancienneté du dernier contrôle). Tirer pour rafraîchir est possible en plus du bouton. Un chiffre inconnu s'affiche « — ».

## Écran Statistiques

Titre de page « Statistiques », puis :

1. **Sélecteur de période** à trois segments : 7 jours, 30 jours, 60 jours (60 par défaut). Le segment choisi porte une coche, fond `primaryContainer`, contour `outline`, hauteur 40, rayon 20. Le choix recharge les deux cartes avec `days` = 7, 30 ou 60. Depuis VAO-26, c'est la seule période de l'application : le même `days` part vers `/stats/entities` (liste des Entités, carte « À surveiller ») et `/stats/entities/{id}` (Détail). Elle est gardée dans l'état de navigation (`rememberSaveable`), survit à la rotation et au retour du Détail, et vaut 60 jours au lancement. L'agent plafonne `days` à ce qu'il garde (`keep_days`) et renvoie la valeur effective : le sélecteur se cale dessus.
2. **Carte « Trafic descendant »** (« Vitesse descendante » jusqu'en V3.1) : en haut à droite une pastille « 99,8 % disponible » (disponibilité de la box sur la période choisie) ; au-dessus du graphique la ligne « Points tracés (moyennes journalières) : moyenne 41 Mb/s · max 58 Mb/s » (moyenne et maximum des points journaliers tracés, `dailyPointsSummary` dans `ChartGeometry.kt`, absente sans point) ; au centre un graphique en aire et ligne, ligne `primary`, aire `primaryContainer`, étiquette d'axe « 60 Mb/s », trois dates sous l'axe (début, milieu, fin, par exemple « 11 oct. », « 10 nov. », « 10 déc. ») ; en bas le titre « Sur les mesures brutes » puis trois chiffres : Moyenne, Minimum, « Pic instantané » (le maximum instantané de `speeds.summary`, qui n'est pas sur l'échelle des moyennes journalières, suivi de son horodatage `max_at` au format court), en Mb/s. Dessous, ligne « Débit de la ligne : 940 Mb/s à 1 Gb/s » (minimum et maximum de `speeds.summary.line_down_mbps` ; « 1 Gb/s (stable) » si les deux sont égaux ; à partir de 1000 Mb/s l'unité devient Gb/s, « 2,5 Gb/s »), absente si l'agent ne fournit pas cette donnée (V3.2). Si une offre Freebox est choisie dans Réglages (V3.2), une ligne « Ligne : 1 Gb/s sur 5 Gb/s annoncés » (maximum de `line_down_mbps` sur la période, comparé au débit maximal de l'offre, `offerComparison` dans `FreeboxOffers.kt`) puis la note « Débit partagé, limité par le port ou le wifi » ; rien si l'offre est « Non précisée » ou si le débit de la ligne est inconnu (aucune valeur par défaut).
3. **Carte « Disponibilité, jour par jour »** : une ligne par composant (Freebox, Home Assistant, Appareils Tapo). Chaque ligne montre le nom, le pourcentage, une bande de barres (une par jour, `okBar`, ou `error` en demi-hauteur si le jour contient une coupure) et une note « 2 coupures · la plus longue : 1 h 50 » ou « 1 coupure · 1 h 20 ». Sans coupure : « Aucune coupure ». Sous le pourcentage, le temps d'arrêt (V3.2, `downtimeNote` dans `ui/Format.kt`, d'après `total_downtime_s`) : « ≈ 1 h 26 d'arrêt sur 30 jours », arrondi à la minute supérieure (40 s donnent « ≈ 1 min »), ou « Aucun arrêt sur 7 jours ». Toucher le bloc d'un composant ouvre le panneau d'un jour (voir plus bas).
4. **Carte « À surveiller (N jours) »** (V3.2), en bas : les 5 entités les moins disponibles sur la période choisie qui ont au moins une coupure (`watchList` dans `StatsViewModel.kt` : `outage_count` ≥ 1, `availability_pct` connu, tri par disponibilité croissante puis `entity_id`), lues dans `/stats/entities?days=N`. Chaque ligne (64 dp) : pastille d'avertissement (rouge `errorContainer` si l'entité est en coupure en ce moment, sinon `neutralChip`), le nom, « 6 coupures · la plus longue : 2 h », et à droite le pourcentage coloré par les seuils ; le nom d'un seul mot tient sur une ligne avec points de suspension au milieu (R1, VAO-65 : jamais coupé en pleine chaîne sur deux lignes, le nom complet reste visible dans le Détail), un nom en plusieurs mots peut passer sur 2 lignes au plus avec césure aux espaces (V3.2-19) ; la note de coupures, sur 2 lignes au plus, lie « la plus » et « longue : 2 h » (durée comprise) par des espaces insécables, de sorte que la césure passe avant « la plus longue » ou entre « plus » et « longue » quand la place manque (police 1,3), mais jamais avant la durée seule ni dans la durée (R2) ; la ligne grandit alors au-delà de 64 dp. Toucher une ligne ouvre le Détail ; son Retour revient à Statistiques. Le lien « Voir les N entités avec coupure » (N = nombre total d'entités avec au moins une coupure sur la période, même règle que la carte) ouvre Entités sur la puce « Avec coupures ». La carte est absente si la liste est vide ou si `/stats/entities` échoue (les autres cartes restent affichées).
5. Barre du bas, onglet Statistiques actif.

Règles de calcul côté application :

- Le nombre de barres de la bande suit la période (7, 30 ou 60), toujours remplissant toute la largeur de la carte.
- Les trois dates sous l'axe sont le premier jour de la période, le jour du milieu et le dernier jour (60 jours finissant le 10 déc. : 12 oct., 11 nov., 10 déc. ; la maquette montre 11 oct. à titre d'exemple). L'échelle haute est le maximum arrondi à son premier chiffre (58 donne 60 Mb/s). Un jour compte comme coupure dès que sa disponibilité est sous 100 %. Un jour sans mesure est une barre basse de 4 dp en couleur `outline` (contraste suffisant, et distinct par sa hauteur, pas seulement par sa couleur, V3.2) ; une légende suit la carte « Disponibilité, jour par jour » et la bande du Détail : V3.2-19, trois petites barres dessinées (5 × 12 dp, mêmes couleurs et hauteurs relatives que les jours : `okBar` pleine, `error` à mi-hauteur, `outline` basse) suivies de « disponible », « coupure », « sans mesure » (plus de caractères ▮▄▁, qui prenaient la couleur du texte).
- Couverture de mesure (V3.2) : quand `observed_pct` de `/stats/components` est sous 95 %, une note « mesuré sur 2 j sur 60 » s'affiche sous la pastille « % disponible » ; rien quand `observed_pct` est absent ou au moins 95. Même note, d'après `/stats/entities/{id}.observed_pct`, sous le pourcentage du Détail. V3.2-18 : le nombre de jours est celui des barres mesurées de la bande (jours partiels compris, `ChartGeometry.measuredDays` ; dans Statistiques, le composant le mieux mesuré), au moins 1, et non plus `observed_pct` arrondi (1,9 % de 60 jours donnait « 1 j » quand la bande montrait 2 jours mesurés).
- Temps d'arrêt avec une couverture partielle (V3.2-18) : quand la note de couverture s'affiche, la note d'arrêt de chaque composant est rapportée à ses jours mesurés, « ≈ 13 h 15 d'arrêt sur 2 j mesurés » (« sur 1 j mesuré »), au lieu de « sur 60 jours ».
- Trop peu de jours pour la courbe (V3.2-18, solution retenue : un message, la plus simple) : quand la carte « Trafic descendant » a moins de `speedChartMinDays` jours mesurés (7, ou la moitié d'une période plus courte : 4 sur 7 jours), le graphique est remplacé par un encadré `neutralChip` de même hauteur « Courbe affichée à partir de 7 jours mesurés (2 j pour l'instant) » ; Moyenne, Minimum et Pic instantané restent affichés.
- Le graphique est dessiné au Canvas Compose à partir de `speeds.daily[].rate_down_mbps.avg` de /stats/box (une moyenne par jour) ; Moyenne, Minimum et Pic instantané viennent de speeds.summary.rate_down_mbps ; les jours sans mesure créent un trou dans la ligne. La ligne au-dessus de la courbe reprend la moyenne et le maximum des seuls points tracés (mêmes valeurs non nulles que le tracé). Le pic instantané est horodaté par `speeds.summary.max_at` (ISO, horodatage de l'échantillon du maximum descendant, null sans mesure) : l'application l'affiche sous la valeur au format court existant de `formatSince` (« 14:02 » le dernier jour de la période, « hier 23:10 », « 08/12 09:30 »), et rien si l'agent est ancien (champ absent) ou si la valeur est illisible.
- Format des nombres : virgule décimale, espace insécable avant % et avant l'unité (« 99,8 % », « 41 Mb/s ») ; durées « 1 h 50 », « 25 min », « 3 j 12 h » ; dates courtes françaises (« 10 déc. »), jour découpé en heure de Paris.
- Couleur du pourcentage d'un composant : normale au-dessus de 99,0 %, `error` en dessous de 95,0 %, texte d'avertissement entre les deux.
- Erreur réseau sans données déjà lues : message « Impossible de charger les statistiques » et un bouton Réessayer. Erreur réseau avec des données déjà lues (V3.2) : un bandeau « Données de 14:02 · Réessayer » en tête, puis les dernières cartes, lisibles (V3.5, VAO-17 : plus d'opacité réduite sur les textes, une pastille « périmé » dans le titre de chaque carte, seul le tracé de la courbe est atténué ; voir « Changements de la V3.5 »). Chargement : cartes avec un indicateur de progression, sans valeurs inventées. Changement de période (V3.2) : tant que les nouvelles données ne sont pas arrivées, une barre de progression fine (`LinearProgressIndicator`, `primary` sur `primaryContainer`) s'affiche sous le sélecteur, au-dessus des anciennes cartes.

## Écrans Entités et Détail d'une entité

**Panneau d'un jour (V3.2, `ui/DaySheet.kt`).** Toucher une bande de jours (le bloc du composant dans Statistiques, la bande et ses dates dans le Détail ; libellé d'action TalkBack « voir les jours avec coupure ») ouvre un panneau du bas (`ModalBottomSheet`) titré du nom du composant (ou « Disponibilité sur N jours » dans le Détail, N = période choisie). Il liste les jours sous 100 % de `daily[]`, le plus récent d'abord, au format « 5 déc. · 98,6 % » ; sans jour de ce genre, « Aucun jour avec coupure ». Les jours sans mesure n'y figurent pas. Dans le Détail, chaque jour est suivi des coupures qui le touchent (heure de Paris, une coupure à cheval sur minuit figure sous les deux jours, une coupure en cours court jusqu'à maintenant), au format des « Dernières coupures » ; seules les coupures renvoyées par `/stats/entities/{id}` (les plus récentes) peuvent y figurer.

### Entités (liste Home Assistant)

1. Titre de page « Entités ».
2. **Recherche** : champ de 56 dp, rayon 28, fond `neutralChip`, texte d'aide « Rechercher parmi 186 entités » (le nombre est le total réel). Elle filtre sur le nom et sur l'identifiant, sans tenir compte des majuscules ni des accents. Dès que le champ n'est pas vide, une croix « Effacer la recherche » (cible de 48 dp) apparaît à droite : elle vide la recherche et remonte la liste (V3.2), ferme le clavier et retire le focus du champ (V3.2-20). VAO-24 : le texte d'aide est aussi le nom accessible permanent du champ pour TalkBack (il reste annoncé avec du texte saisi, le rôle « champ de saisie » venant du champ lui-même) ; la touche « Rechercher » du clavier ferme le clavier et retire le focus.
3. **Puces de filtre** (hauteur 40, rayon 10, puce cochée avec coche et fond `primaryContainer`), sur une rangée en défilement horizontal. V3.4 (VAO-6) : deux familles qu'on peut combiner. Famille disponibilité : « Toutes », « Indisponibles · 3 » (icône avertissement rouge), « Disponibles · 183 » et « Avec coupures · N » (entités avec au moins une coupure sur la période, même règle que « À surveiller » ; le compteur suit la puce de type choisie). Un séparateur vertical (1 × 24 dp, jeton `outline`, l'`outline` de Material) la sépare de la famille type : « Boutons » (`button` et `input_button`), « Volets » (`cover`), « Détecteurs » (`binary_sensor`), chacune seulement s'il en existe, puis les trois autres types les plus fréquents (à égalité, par domaine) et « Autres » (tous les types restants) s'il en reste. Une puce par famille au plus ; toucher une puce cochée la décoche ; « Toutes » est cochée quand aucune puce n'est cochée et la toucher efface les deux familles (pas la recherche). La rangée défile automatiquement vers la puce de type cochée, à la sélection et à chaque reconstruction de l'écran (donc au retour du Détail, VAO-30). « Indisponibles + Volets » montre les volets en panne. Les nombres N et M comptent les entités de la puce de type choisie (toutes sans type), sans tenir compte de la recherche. Au-delà de la maquette : la puce « Disponibles » et la famille type combinable (note d'écart). En V3.3 : « Toutes » par défaut, « Indisponibles · N », les quatre types les plus fréquents et « Autres », exclusives. VAO-24 : la zone tactile de chaque puce est un conteneur explicite d'au moins 48 dp (`heightIn`), le dessin de la puce restant à 40 dp.
4. **Groupes par appareil** (V3.4, VAO-6) : chaque entité se range sous son appareil Home Assistant (`device_id` et `device_name` de `/entities`, VAO-11). En-tête « Caméra garage · 4 » (titre, une ligne avec points de suspension), groupes dans l'ordre alphabétique du nom d'appareil (sans accents ni majuscules), puis `device_id` pour deux appareils du même nom ; les entités sans appareil (`sun.sun`, une zone…) sont dans « Sans appareil », en dernier. Le nombre de l'en-tête compte les lignes affichées ; un groupe sans ligne après filtre n'apparaît pas. Dans un groupe, le nom de la ligne retire le nom de l'appareil quand il commence par lui (accents et majuscules ignorés), suivi d'une espace ou d'un séparateur (`-`, `_`, `:`, `·`, `/`, `–`, `—`) : « Mouvement » au lieu de « Caméra garage Mouvement », première lettre en majuscule ; s'il ne reste rien, ou si le nom ne commence pas ainsi, le nom complet reste (`shortName` dans `EntityModel.kt`). Les lignes d'un groupe sont triées par ce nom court, puis `entity_id`. La recherche porte toujours sur le nom complet et l'identifiant ; le Détail montre le nom complet. **Repli** : quand `devices_known` est faux ou absent (agent ancien, ou premier `/entities` juste après un redémarrage de l'agent, VAO-12), la liste garde les groupes par type de la V3.3 décrits ci-dessous, sans message d'erreur.
   **Groupes par type** (V3.3, et repli de la V3.4) : en-tête « Lumières · 12 », « Capteurs · 64 », « Prises · 8 », chacun suivi d'une carte blanche de lignes de 64 dp. Les groupes sont rangés dans l'ordre alphabétique du libellé affiché (sans tenir compte des accents ni des majuscules), puis du domaine ; un type sans libellé français garde son nom technique (« custom\_domain ») et se range parmi les libellés français à ce nom. Les libellés couvrent les domaines courants de Home Assistant (Alarmes, Boutons, Caméras, Scènes, Scripts, Mises à jour, Météo, Zones…, liste complète dans `EntityModel.kt`). Les puces gardent leur ordre (V3.4 : celui de la famille type).
5. **Ligne d'entité** : pastille d'icône ronde de 40 à gauche ; au centre le nom (16, une ligne ; VAO-29 : quand l'entité n'a pas de nom, le titre affiché est son `entity_id` et il est coupé au milieu (`TextOverflow.MiddleEllipsis`), pour garder le début et la fin de l'identifiant : `cutTitleInTheMiddle` dans `EntityModel.kt` ; un nom Home Assistant long reste coupé à la fin, R1) et une ligne d'état (14, 2 lignes au plus avec points de suspension à la fin, V3.4 VAO-8 ; ligne d'au moins 64 dp qui grandit si besoin) ; à droite le pourcentage de disponibilité (14, poids 500, coloré selon les seuils comme dans Statistiques, `pctColor` de `ui/Thresholds.kt`, V3.2) au-dessus du libellé de la période choisie (« 30 jours », 12 ; VAO-26). VAO-25 : le qualificatif du seuil suit le pourcentage (« 99,4 % · fiable », « 96,1 % · à surveiller », « 71,0 % · faible »), même encre que lui, rien quand la disponibilité est inconnue ; la zone du pourcentage est annoncée par TalkBack « disponibilité 99,4 pour cent, fiable ».
6. Barre du bas, onglet Entités actif.

**Légende des seuils (VAO-25).** Une ligne de 12 en `onSurfaceVariant` au-dessus de la liste, quand elle a des lignes : « ≥ 99 % fiable · ≥ 95 % à surveiller · sinon faible ». À la police 1,3 elle peut passer sur deux lignes (R1/R2), sans texte coupé.

**Noms échappés en HTML (VAO-32).** Home Assistant renvoie certains noms d'entités et d'appareils échappés en HTML (« 50&quot; QLED »). L'application les décode pour l'affichage et la recherche (`decodeHtmlEntities` dans `EntityModel.kt`) : entités nommées courantes (« &quot; », « &amp; », « &lt; », « &gt; », « &nbsp; ») et formes numériques (« &#39; », « &#x22; »). Le décodage a lieu une seule fois (« &amp;quot; » s'affiche « &quot; ») en un seul passage. L'identifiant `entity_id` garde sa valeur brute, comme côté agent. La recherche porte sur le nom décodé : chercher « 50" » trouve « 50&quot; ». Le nom de l'appareil est décodé aussi dans les en-têtes de groupe et avant le calcul du nom court.

| Exemple | Ligne d'état | Disponibilité | Pastille d'icône |
| --- | --- | --- | --- |
| Salon (lumière) | Allumée · 80 % | 100 % | bleue |
| Chambre (lumière) | Éteinte | 99,9 % | grise (`neutralChip`) |
| Température du salon | 21,5 °C | 100 % | bleue |
| Humidité salle de bain | 58 % | 99,7 % | bleue |
| Porte d'entrée | Fermée | 100 % | bleue |
| Prise du bureau | Indisponible depuis 3 h, texte `onErrorContainer` | 94,2 % | rouge (`errorContainer`) |

La disponibilité de chaque ligne est celle de `/stats/entities` sur la période choisie (la même que Statistiques, Entités et Détail depuis VAO-26). Elle est lue à l'ouverture de l'onglet, alors que le Détail relit `/stats/entities/{id}` à chaque ouverture : pour une entité en coupure en ce moment, le Détail peut donc montrer un pourcentage un peu plus bas que la ligne (95,2 % contre 94,8 % avec deux jours observés : environ 12 minutes de coupure en plus). C'est voulu (V3.2-21, G11) ; tirer pour rafraîchir met la liste à jour. Les lignes d'une entité sans historique affichent « — ». Les lumières et les prises s'affichent « Allumée » (avec la luminosité en % pour une lumière) ou « Éteinte » (seules elles ont la pastille grise quand elles sont éteintes) ; un détecteur d'ouverture (porte, fenêtre, porte de garage, ouvrant) affiche « Ouverte » ou « Fermée » avec une pastille bleue ; les nombres prennent la virgule décimale. V3.2 : les autres détecteurs (`binary_sensor` qui n'est pas un ouvrant) affichent « Détecté » ou « Rien » ; l'état horodaté d'un bouton (`button`, `input_button`) s'affiche « Appuyé hier 19:09 » et celui d'un événement (`event`) « Dernier : 10/12 19:09 » (même format que « Dernier changement ») ; une table traduit les états courants : `home` « À la maison », `not_home` « Absent », `idle` « Inactif », `playing` « Lecture », `paused` « En pause », `above_horizon` « Levé », `below_horizon` « Couché », `locked` « Verrouillée », `unlocked` « Déverrouillée ». Les autres états, et un horodatage illisible, sont affichés tels que Home Assistant les envoie. Le titre de la bannière du Détail utilise le même texte. Un appui sur une ligne ouvre le Détail. Homonymes (V3.2-22, `homonymHints` dans `EntityModel.kt`) : quand plusieurs entités ont le même nom affiché (majuscules et accents ignorés ; V3.4, VAO-6 : le nom court, comparé dans chaque groupe d'appareil), la fin de leur `entity_id` (« camera_salon_tilt_down », ou l'`entity_id` entier si cette fin est aussi partagée) s'affiche sur sa propre ligne, au-dessus de l'état, en une seule ligne avec points de suspension au milieu (V3.4 VAO-8 ; en V3.2, « identifiant · état » sur 2 lignes coupait l'identifiant au milieu du mot)  ; jusqu'à la V3.3, l'API ne fournissait pas le nom de l'appareil.

Une entité est indisponible quand son état est `unavailable` ou quand l'agent a une coupure ouverte ; l'état `unknown` s'affiche « Inconnu », pastille bleue, et n'est pas compté dans « Indisponibles » (même règle que le modèle de données, qui ne change pas en V3.1). Une entité `unknown` avec une coupure ouverte côté agent reste indisponible : c'est l'agent qui décide.

Le retour du Détail garde la position de la liste (ainsi que la recherche et la puce choisie) ; un changement de puce ou de recherche ramène la liste en haut. Ouvrir l'onglet Entités depuis un autre onglet (barre du bas, rail, ligne Home Assistant de l'Accueil, « Voir les N entités avec coupure » de Statistiques) recharge la liste, la montre depuis le haut, remet la puce demandée sans puce de type (« Indisponibles » par défaut, « Avec coupures » depuis « À surveiller », V3.5 VAO-19) et vide la recherche ; la recherche et les puces ne sont gardées qu'au retour du Détail. Liste vide (V3.5, VAO-18 ; fonction pure `emptyListMessage(total, filter, query)` dans `EntityModel.kt`) : quatre cas. **Liste réellement vide** (aucune entité renvoyée par l'agent) : « Aucune entité ne correspond », sans bouton. **Recherche sans résultat** : « Aucune entité ne correspond à « lampe » » (le terme saisi, espaces de bord retirés) et un bouton « Effacer la recherche » qui vide le champ, ferme le clavier, retire le focus et remonte la liste ; ce cas passe avant le filtre, même avec « Indisponibles » cochée. **« Indisponibles » cochée sans recherche** : « Aucune entité indisponible pour l'instant » (la puce reste cochée) et un bouton « Voir toutes les entités » qui remet « Toutes ». **Autre filtre sans résultat** (« Disponibles », une puce de type) : « Aucune entité ne correspond à ce filtre » et le même bouton « Voir toutes les entités ». Le bouton est un `TextButton` Material 3 aux couleurs du thème (texte `primary` sur le fond de l'écran, contraste d'au moins 4,5 pour 1 dans les deux thèmes), zone tactile d'au moins 48 dp, libellé sur 2 lignes au plus ; le message occupe 3 lignes au plus, points de suspension à la fin (R1, R2). En Expanded, si l'entité affichée à droite sort de la liste (filtre, rechargement), le détail reste affiché et aucune ligne n'est surlignée.

### Détail d'une entité

Ouvert sans barre du bas. Barre du haut : flèche Retour et le nom de l'entité (« Prise du bureau »), décodé des entités HTML comme dans la liste (VAO-32).

1. **Bannière d'état** (rayon 28) : icône de 44, titre (« Indisponible », ou l'état de l'entité quand elle répond ; « Inconnu » pour l'état `unknown`, bannière verte), « depuis 11:04 · il y a 3 h », et une puce avec l'identifiant (« switch.prise\_bureau »). Rouge quand l'entité est indisponible, verte sinon.
2. **Carte « Disponibilité sur N jours »** (N = période choisie, VAO-26) : pourcentage en grand (94,2 %), ligne « 9 coupures · 3 j 12 h au total », bande de N barres (une par jour, `okBar` ou `error`), dates de début et de fin en dessous (« 11 oct. », « 10 déc. »). VAO-25 : le pourcentage prend sa couleur de seuil (`pctColor`) et son qualificatif (« 94,2 % · faible »), annoncés par TalkBack « disponibilité 94,2 pour cent, faible » ; le résumé des coupures passe sous le pourcentage, qui ne tient plus à côté de lui avec son qualificatif.
3. **Carte « Dernières coupures »** : lignes de 56 dp avec pastille d'icône de 36. Format : « Aujourd'hui, depuis 11:04 » avec « En cours · 3 h » en rouge ; « 5 déc., de 02:10 à 13:30 » avec « 11 h 20 » ; « 28 nov., de 18:45 à 19:10 » avec « 25 min ». Les plus récentes d'abord, trois lignes affichées, au plus dix si on déroule (ligne « Voir tout (n) » / « Réduire »). Une fin sur un autre jour que le début s'écrit « Hier, de 23:30 à aujourd'hui 00:20 ». Le titre et la durée (« 7 h 44 · agent arrêté pendant la coupure ») peuvent passer sur 2 lignes plutôt que d'être coupés (V3.2-19). La carte est toujours présente (V3.2) : sans coupure, elle affiche « Aucune coupure sur N jours » (N = période choisie).
4. **Carte « Attributs »** : trois lignes d'abord, dans cet ordre : Nom (nom d'affichage), Type (« Prise (switch) » : libellé français puis domaine entre parenthèses ; un type sans libellé français s'affiche avec le domaine seul, « custom\_domain », sans le répéter), Dernier changement (heure « 11:04 »). Les autres attributs renvoyés par Home Assistant (unité, classe d'appareil, luminosité, etc.) se placent après ces trois lignes dans la même carte, triés par nom. V3.2-22 : les clés connues sont traduites et suivent directement les trois lignes, triées par libellé (`groupAttributes` dans `EntityModel.kt` : `unit_of_measurement` « Unité », `device_class` « Classe d'appareil », `state_class` « Type de mesure », `icon` « Icône », `brightness` « Luminosité », `color_mode` « Mode de couleur », `battery_level` « Batterie », `temperature` « Température », `current_temperature` « Température actuelle », `latitude`, `longitude`, `attribution` « Source », `entity_picture` « Image ») ; les clés sans traduction (`restored`, `supported_features`…) sont regroupées à la fin sous un intertitre « Autres attributs », avec leur nom brut. Rien n'est masqué (sauf `friendly_name`, déjà affiché en « Nom »). C'est un ajout par rapport à la maquette, qui ne montre que les trois premières lignes ; il garde la promesse de la v1 de montrer le maximum d'informations. V3.4 (VAO-9) : dans chaque ligne, le nom prend la largeur dont il a besoin, jusqu'à 50 % de la ligne, sur une seule ligne ; la valeur prend le reste, alignée à droite, 3 lignes au plus. Un nom plus large que 50 % passe sur sa propre ligne (points de suspension à la fin s'il dépasse même la ligne entière) et la valeur se place dessous, alignée à droite. Un nom n'est jamais coupé au milieu du mot. Lignes d'au moins 44 dp.

Les raisons d'une fin de coupure sont affichées en français à la suite de la durée (« 25 min · revenue »), sans changer la maquette quand la raison est absente : `recovered` « revenue », `agent_stopped` « agent arrêté pendant la coupure », `entity_removed` « entité supprimée ». Quand les statistiques sont absentes (agent injoignable, plus ancien ou sans /stats), les cartes Disponibilité et Dernières coupures sont remplacées par une seule carte « Statistiques indisponibles » avec un bouton « Réessayer » qui relance le chargement ; sur un jeton refusé (401), la carte affiche « Jeton refusé : vérifiez le jeton dans les réglages » avec un bouton « Ouvrir les réglages ». La bannière et les attributs restent affichés. Une entité inconnue de l'agent (404 `entity_not_found`) affiche « Entité introuvable » avec un bouton Retour.

## Réglages, données et critères d'acceptation

### Réglages

Écran ouvert depuis Plus d'options → Réglages, sans barre du bas, flèche Retour. Il garde les champs déjà présents dans la v1 (adresse de l'agent, jeton d'accès) et ajoute en premier un bloc « Apparence » : une carte « Thème » (icône lune, la valeur actuelle en sous-titre) avec un sélecteur à trois boutons, Système, Clair, Sombre (hauteur 40, rayon 20, le choix actif porte une coche sur fond primaryContainer). Un appui change le thème immédiatement. Viennent ensuite les cartes « Connexion à l'agent » et « À propos » (version 3.2, lue depuis le paquet installé, jamais écrite en dur). Au premier lancement, sans adresse ni jeton, il n'y a nulle part où revenir : la flèche Retour et le geste Retour sont désactivés. Entre « Apparence » et « Connexion à l'agent » (V3.2), une carte « Ma box » : une seule ligne « Offre Freebox » (icône de la box, celle de la ligne Freebox de l'Accueil ; valeur actuelle en sous-titre ; chevron), qui ouvre un panneau du bas (`ModalBottomSheet`, V3.2-22, pour que « Connexion à l'agent » reste visible sans défiler) titré « Offre Freebox » avec une liste de choix à cocher ; un choix ferme le panneau ; une ligne de 48 dp par offre (groupe de boutons radio pour TalkBack, coche sur le choix actif, débit maximal « jusqu'à 8 Gb/s » en sous-titre) : « Non précisée » (par défaut), puis les offres de la table ci-dessous. Le choix est enregistré dans les SharedPreferences d'affichage, à côté du thème (clé `freebox_offer`, valeurs `none`, `ultra`, `ultra_essentiel`, `pop`, `pop_s`, `revolution_light` ; une valeur inconnue relue donne « Non précisée »). Ce n'est pas un secret et rien n'est envoyé à l'agent. L'écran reprend les cartes, la police et les jetons du thème ; il n'est pas dans la maquette, son aspect suit donc les composants communs. Le jeton reste dans le stockage de l'application, jamais dans le code ni dans l'APK. Le jeton est masqué à l'ouverture ; un bouton œil de 48 dp dans le champ (« Afficher le jeton » / « Masquer le jeton » pour TalkBack) l'affiche puis le masque, et il est de nouveau masqué à chaque ouverture de l'écran (VAO-21). Sous le titre « Connexion à l'agent », la mention « Modifications non enregistrées » apparaît dès que l'adresse ou le jeton saisis diffèrent des valeurs enregistrées (espaces ignorés, fonction pure `settingsChanged`) et disparaît à « Enregistrer » ; la confirmation « Réglages enregistrés » s'affiche à côté du bouton Enregistrer, donc reste visible quand le clavier est ouvert.

**Tester la connexion (V3.2).** Un bouton « Tester la connexion », au-dessus d'« Enregistrer », fait un seul `GET /status` avec l'adresse et le jeton en cours de saisie (`testConnection` dans `ConnectionTest.kt`), sans rien enregistrer ni envoyer d'autre. Pendant le test le bouton affiche « Test en cours… ». Le résultat s'affiche sous le champ concerné : sous le jeton, « Agent joint, jeton accepté » (200 et réponse lisible) ou « Jeton refusé » (401, en rouge) ; sous l'adresse, en rouge, « Agent injoignable à cette adresse » (pas de réponse) ou « Réponse inattendue : est-ce bien l'agent ? » (autre code HTTP ou réponse illisible). Une adresse mal formée affiche le message d'adresse invalide sans test. Modifier un champ efface le résultat.

### Offres Freebox (table datée du 2026-12-11)

Débits descendants maximaux théoriques en fibre des offres Freebox en vente, vérifiés le 11 décembre 2026 sur free.fr :

| Offre | Débit descendant maximal | Valeur dans l'enum |
| --- | --- | --- |
| Freebox Ultra | jusqu'à 8 Gbit/s (fibre 10G-EPON) | 8000 Mb/s |
| Freebox Ultra Essentiel | jusqu'à 8 Gbit/s (fibre 10G-EPON) | 8000 Mb/s |
| Freebox Pop | jusqu'à 5 Gbit/s partagés (2,5 Gbit/s sur 1 port Ethernet, 1 Gbit/s sur 2 ports, 0,5 Gbit/s en wifi) | 5000 Mb/s |
| Freebox Pop S (série spéciale) | jusqu'à 5 Gbit/s partagés (mêmes limites que Pop) | 5000 Mb/s |
| Freebox Révolution Light (série spéciale) | jusqu'à 1 Gbit/s (valeur générale de la fiche, aucune exception pour cette box) | 1000 Mb/s |

Sources : « Fiche pédagogique des débits » de Free, https://www.free.fr/data/pdf/fiche_pedagogique_debit.pdf (document créé le 9 avril 2025, lu le 11 décembre 2026 : « Un débit descendant maximum théorique jusqu'à 1 Gbit/s (jusqu'à 8 Gbit/s avec Freebox Ultra, Freebox Ultra Essentiel et Freebox Delta en Technologie Fibre 10G-EPON et jusqu'à 5 Gbit/s partagés (jusqu'à : 2,5 Gbit/s sur 1 port Ethernet, 1 Gbit/s sur 2 ports Ethernet et 0,5 Gbit/s en Wi-Fi) avec Freebox Pop ou Pop S) ») ; liste des offres en vente : https://www.free.fr/freebox/ (Pop « Fibre jusqu'à 5 Gbit/s partagés », Ultra Essentiel et Ultra « Fibre jusqu'à 8 Gbit/s », séries spéciales Pop S et Révolution Light). La Freebox Delta, citée par la fiche mais absente des offres en vente, n'est pas dans la liste. Ces valeurs se mettent à jour dans `FreeboxOffers.kt` et dans cette table, ensemble.

### Données lues par l'application

Aucune route nouvelle côté agent : la V3 est une refonte d'interface sur l'API déjà spécifiée. En V3.2, seule `/status` évolue, de façon compatible (V3.2-21 change aussi, sans nouveau champ, le début d'une coupure d'entité déjà en cours au démarrage de l'agent et le sens de `longest_outage_s`, voir le modèle de données) : le composant `tapo` porte la liste `offline` des appareils hors ligne, et le contrôle Tapo compte l'état `unknown` en ligne (règle E4), voir le modèle de données. Le modèle de données SQLite et le plan de l'agent ne changent donc pas ; leur vérification pour la V3 a conclu à aucune modification.

| Écran | Données | Route |
| --- | --- | --- |
| Accueil | état des composants, heure de mise à jour, débits | `/status` |
| Accueil | disponibilité de la box (30 j), débit moyen (7 j) | `/stats/box` |
| Statistiques | vitesse (graphique, moyenne, minimum, maximum, horodatage du pic), disponibilité de la box | `/stats/box` avec `days` = 7, 30 ou 60 |
| Statistiques | disponibilité par composant, jours, coupures | `/stats/components` avec `days` |
| Statistiques | carte « À surveiller » (V3.2) | `/stats/entities` avec `days` |
| Entités | liste et états ; disponibilité sur la période choisie (7/30/60 jours) | `/entities` fusionné avec `/stats/entities` par `entity_id`, avec `days` |
| Entités | appareil Home Assistant de chaque entité (VAO-11), groupes par appareil et noms courts (VAO-6) | `/entities` : `device_id`, `device_name`, `devices_known` ; dans l'application, `Entity.deviceId`, `Entity.deviceName` (nuls par défaut) et `EntitiesResponse.devicesKnown` (faux par défaut) ; côté agent, appareils préchargés au démarrage (VAO-12), forme inchangée |
| Détail | attributs, état | `/entities` |
| Détail | disponibilité, jours, dernières coupures | `/stats/entities/{entity_id}` avec `days` |

**Appareil Home Assistant dans `/entities` (VAO-11, agent).** L'agent ajoute à chaque entité de `/entities` deux champs, et un champ à la réponse. Les champs existants ne changent pas ; une application V3.3 ignore les nouveaux (`ignoreUnknownKeys`). La base SQLite ne change pas.

| Champ | Type | Sens |
| --- | --- | --- |
| `entities[].device_id` | texte ou `null` | Identifiant de l'appareil Home Assistant de l'entité ; `null` pour une entité sans appareil (`sun.sun`, une zone…) ou quand les appareils sont inconnus |
| `entities[].device_name` | texte ou `null` | Nom donné à l'appareil par l'utilisateur dans Home Assistant (`name_by_user`) s'il existe, sinon le nom de l'appareil (`name`) ; `null` sans appareil |
| `devices_known` | booléen | Vrai quand l'agent a pu lire les appareils au moins une fois (le dernier résultat lu sert alors). Faux : tous les appareils sont `null` et l'application garde les groupes par type |

Exemple : `{"generated_at": "…", "devices_known": true, "entities": [{"entity_id": "binary_sensor.camera_garage_motion", "domain": "binary_sensor", "state": "off", "friendly_name": "Caméra garage Mouvement", "unit": null, "last_changed": "…", "attributes": {…}, "device_id": "8f2c…", "device_name": "Caméra garage"}]}`.

Lecture : un seul `POST /api/template` à Home Assistant (`DEVICES_TEMPLATE` dans `collectors/home_assistant.py` : pour chaque entité de `states`, `device_id(entity_id)`, `device_attr(…, 'name_by_user')` et `device_attr(…, 'name')`, rendu en JSON par `to_json`), délai de 20 s depuis VAO-12 (5 s en VAO-11). Le résultat est gardé en mémoire (`DeviceCache` dans `devices.py`) : relu au plus toutes les 10 minutes, ou plus tôt quand une entité inconnue apparaît, mais jamais moins d'une minute après la lecture précédente (réussie ou non), et jamais deux lectures à la fois. **VAO-12** : la lecture se fait toujours dans une tâche de fond. L'agent la lance dès son démarrage (préchargement, à côté du cycle de collecte et de la purge, annulé à l'arrêt) ; s'il échoue, un seul nouvel essai a lieu 60 s plus tard. `/entities` lance la lecture quand elle est due, puis attend au plus 5 s une lecture en cours : passé ce délai, il répond avec le dernier résultat (ou `devices_known: false`) et la lecture continue en fond, pour le `/entities` suivant. `/entities` ne dure donc jamais plus longtemps qu'en VAO-11, et le premier `/entities` après un redémarrage a déjà les appareils quand Home Assistant répond. Le modèle écrit chaque ligne directement (plus de liste recopiée à chaque entité) ; la réponse garde la même forme. Le cycle de collecte de 60 s ne fait aucun appel en plus. Échec (401 ou 403 si le jeton n'a pas les droits d'administrateur, délai, réponse illisible) : dernier résultat connu, sinon `devices_known: false` ; `/entities` ne répond jamais 503 pour les appareils (il répond toujours 503 quand `/api/states` est injoignable). Le journal note la cause de l'échec, sans jeton ni adresse : « HTTP 403 », « délai dépassé (20 s) », « injoignable » ou « réponse illisible » (VAO-12 ; en VAO-11, délai et injoignable se confondaient).

Seuils des couleurs : bon ≥ 99,0 %, attention de 95,0 % à 99,0 %, mauvais < 95,0 %. Périodes 7 / 30 / 60 jours. Ces valeurs sont des propositions, modifiables dans `Thresholds.kt`.

### Critères d'acceptation

- Chaque écran, rendu sur un téléphone de 390 dp de large, se superpose à la planche correspondante de la maquette (libellés, ordre, tailles, couleurs).
- La version de l'application est 3.2 (versionCode 5) ; l'icône est l'icône B, y compris en version monochrome.
- Les trois choix de thème fonctionnent, le choix survit à un redémarrage, et les quatre écrans sont lisibles en clair et en sombre.
- Aucun jeton, aucune adresse privée ni topic ntfy ne figure dans l'APK.
- Mode lecture seule : aucune commande n'est envoyée à l'agent (le test de connexion des Réglages est une lecture de `/status`).
- Les tests unitaires (formats, seuils, bannière, fusion des entités, géométrie du graphique) passent, et `assembleDebug` compile.

## Changements de la V3.1

Version 3.1 (versionCode 4), corrections des écarts relevés au test complet du 11 décembre 2026 (`doc/superpowers/verification-v3.md`). L'agent, son API, la base et les modèles de données ne changent pas.

- **E1, position perdue au retour du Détail.** L'état de la liste des entités est gardé tant qu'on reste dans Entités ou dans le Détail : le retour du Détail retrouve la même position, la même recherche et la même puce.
- **E2, position gardée au changement de filtre.** Un changement de puce ou de recherche ramène la liste en haut. Ouvrir l'onglet Entités depuis un autre onglet la montre aussi depuis le haut.
- **E3, types non traduits.** Les libellés français couvrent les domaines courants de Home Assistant ; un domaine sans libellé garde son nom technique, sans répétition dans le Détail ; les groupes sont rangés par libellé affiché.
- **E4, `unknown` traité comme une panne.** L'état `unknown` s'affiche « Inconnu » et n'est plus compté comme indisponible, conformément au modèle de données ; une coupure ouverte côté agent reste prioritaire.

## Changements de la V3.2

Version 3.2 (versionCode 5) : les 14 suggestions de la revue UI/UX du 11 décembre 2026 (`doc/revues/2026-12-11-revue-ui.md`), plan `doc/superpowers/plan/app-v3.2.md`. L'application reste en lecture seule, sans nouvelle dépendance. Côté agent, seule `/status` évolue, de façon compatible (liste `offline` de Tapo, `unknown` compté en ligne) ; le schéma SQLite ne change pas (voir le modèle de données). Le détail de chaque point est dans les sections ci-dessus, marqué « V3.2 ».

- **V3.2-1, schéma de couleurs Material complet** (suggestion 6) : jeton `onPrimary`, tous les rôles du schéma pris dans les jetons, plus de teinte violette par défaut.
- **V3.2-2, accessibilité TalkBack** (5) : sélecteurs en boutons radio, puces en cases, onglets en onglets, description des bandes de jours, titre de bannière annoncé, en-têtes de groupe.
- **V3.2-3, trafic et débit de la ligne** (1) : « Trafic moyen » à l'Accueil, carte « Trafic descendant » avec « Pic instantané » et « Débit de la ligne », ligne Freebox « Ligne 1 Gb/s · trafic 42 Mb/s ↓ ».
- **V3.2-4, couverture de mesure** (2) : note « mesuré sur 2 j sur 60 », jours sans mesure en barre basse `outline`, légende des bandes.
- **V3.2-5, agent** (3 d) : Tapo `unknown` compté en ligne, liste `offline` dans `/status`.
- **V3.2-6, bannière explicite et panneau Tapo** (3 a, b, c) : le composant en panne est nommé ; panneau « Appareils Tapo ».
- **V3.2-7, états Home Assistant traduits** (4) : boutons, événements, détecteurs et états courants en français.
- **V3.2-8, recherche effaçable** (7) : croix « Effacer la recherche », recherche vidée à l'ouverture de l'onglet.
- **V3.2-9, icônes par domaine** (8) : une icône dessinée par famille de domaines.
- **V3.2-10, chargement et hors ligne** (9) : heure du dernier contrôle et de la dernière réponse, barre de progression au changement de période, anciennes cartes atténuées avec « Réessayer ».
- **V3.2-11, pastille VPN** (10) : « Réseau local » neutre quand l'agent répond sans VPN.
- **V3.2-12, carte « À surveiller »** (11) : les 5 entités les moins fiables de la période, vers le Détail (retour à Statistiques) ou « Voir tout » vers Entités filtrées.
- **V3.2-13, temps d'arrêt et panneau d'un jour** (12) : « ≈ 1 h 26 d'arrêt sur 30 jours », panneau des jours sous 100 % (avec leurs coupures dans le Détail).
- **V3.2-14, offre Freebox** (13) : carte « Ma box » dans Réglages, comparaison « Ligne : 1 Gb/s sur 5 Gb/s annoncés » dans Statistiques, table des offres datée et sourcée.
- **V3.2-15, cohérence** (14) : pourcentages d'Entités colorés, carte « Dernières coupures » toujours présente, chevrons et lignes Freebox et Tapo cliquables à l'Accueil, bouton « Tester la connexion » dans Réglages.
- **Corrections après vérification (V3.2-17 à 22)**, écarts G1 à G15 de `verification-v3.md` : Accueil sans texte tronqué et pastille « Réseau local » à icône de maison ; couverture et temps d'arrêt comptés sur les jours mesurés, message à la place d'une courbe trop courte ; légende dessinée ; position de Statistiques gardée au retour du Détail, clavier fermé par « Effacer la recherche » ; agent : coupure d'une entité déjà indisponible au démarrage datée de son `last_changed` (ou prolongée), « la plus longue » égale à la durée affichée dans le Détail ; offre Freebox dans un panneau, « Autres attributs », homonymes distingués.
- **V3.2-16, version** : versionName 3.2, versionCode 5. La vérification sur le téléphone (test complet de `CLAUDE.md`, TalkBack, panneaux) est faite à part par l'utilisateur et consignée dans `doc/superpowers/verification-v3.md`.

## Changements de la V3.3 : tablette

Version 3.3 (versionCode 6), ticket Linear VAO-5, plan `doc/superpowers/plan/app-v3.3.md`. Deuxième cible : Galaxy Tab S6 Lite **en paysage** (2000 × 1200 px, environ 1 333 × 800 dp). Le Galaxy S25 garde exactement le rendu de la V3.2. **Aucun modèle de données ne change** : ni l'agent, ni son API, ni la base SQLite ; l'application reste en lecture seule, sans nouvelle dépendance (ni `material3-window-size-class`, ni `material3-adaptive`).

### Classes de largeur
La mise en page dépend seulement de la largeur de la fenêtre (`LocalConfiguration.current.screenWidthDp`), par la fonction pure `layoutFor(widthDp)` :

| Classe | Largeur | Appareil |
| --- | --- | --- |
| Compact | < 600 dp | Galaxy S25 (environ 412 dp) : V3.2 inchangée |
| Medium | 600 à 839 dp | Tablette en portrait : rail et contenu centré, sans travail dédié |
| Expanded | ≥ 840 dp | Tablette en paysage : mise en page décrite ci-dessous |

Le manifeste ne verrouille pas l'orientation (le S25 serait touché) ; pour garder la tablette en paysage, on verrouille la rotation sur la tablette.

### Comportement par écran
| Écran | Compact (S25) | Medium | Expanded (tablette en paysage) |
| --- | --- | --- | --- |
| Navigation | Barre du bas de 80 dp | Rail à gauche | Rail maison à gauche, 80 dp, fond `navBar`, pastille 64 × 32 `primaryContainer` de l'onglet actif, pas de barre du bas |
| Accueil | Une colonne | Centré, max. 840 dp | Deux colonnes de même largeur, max. 1 200 dp au total, centrées : bannière d'état et les deux cartes de KPI (largeur bornée à 320 dp) à gauche, section « Appareils » à droite |
| Statistiques | Une colonne | Centré, max. 840 dp | Max. 1 200 dp, centré : sélecteur de période à 320 dp au plus, aligné à gauche ; « Trafic descendant » à gauche ; « Disponibilité, jour par jour » et « À surveiller » à droite ; graphique de 160 dp au lieu de 96 |
| Entités | Liste plein écran | Centrée, max. 840 dp | Liste à gauche (420 dp depuis la V3.4, 380 dp en V3.3) et détail à droite ; panneau vide (icône, « Choisis une entité », « N entités · M indisponibles » selon les puces et la recherche, bouton « Voir les indisponibles ») tant que rien n'est choisi |
| Détail | Plein écran, par-dessus | Centré, max. 840 dp | Ouvert depuis Entités : panneau de droite, sans flèche « Retour », ligne choisie sur fond `primaryContainer` (annoncée « sélectionnée » ; depuis la V3.4, VAO-10, ses textes sont en `onPrimaryContainer` et sa pastille porte un liseré `surface` de 2 dp) ; ouvert depuis « À surveiller » : plein écran centré à 840 dp, sans rail, comme en V3.2 |
| Réglages | Plein écran | Centré, max. 600 dp | Centré, max. 600 dp |
| Panneaux (jours, Tapo, offre Freebox) | `ModalBottomSheet` | Largeur max. 640 dp | Largeur max. 640 dp |

### Navigation et retour
L'état de navigation reste celui de la V3.2 (`screen`, `settingsFrom`, `detailFrom`, entité choisie, tous gardés à la rotation). En Expanded, l'état « Détail ouvert depuis Entités » est dessiné en deux panneaux (`isListDetail`) ; le rail met alors en évidence l'onglet Entités. Le retour système applique la même fonction `back` qu'en V3.2 : depuis le détail il revient à Entités, ce qui efface la sélection (liste seule, message « Choisis une entité ») ; un second retour mène à l'Accueil. Une rotation vers le portrait montre l'entité choisie en plein écran ; le retour vers le paysage retrouve les deux panneaux.

### Tâches réalisées (plan V3.3)
- **V3.3-1** : `layoutFor`, `LocalAppLayout`, largeur max. par écran (`contentMaxWidthDp`).
- **V3.3-2** : rail de navigation (`usesRail`, `navTab`).
- **V3.3-3** : Accueil en deux colonnes.
- **V3.3-4** : Statistiques en deux colonnes, `SpeedChart` à hauteur réglable (96 dp par défaut, 160 dp en Expanded).
- **V3.3-5** : Entités et Détail côte à côte (`isListDetail`, `paneSelection`), libellé « Choisis une entité ».
- **V3.3-6** : Réglages à 600 dp, panneaux à 640 dp au plus (`SHEET_MAX_WIDTH`).
- **V3.3-7** : versionName 3.3, versionCode 6 ; « À propos » affiche 3.3. La vérification sur les deux appareils (V3.3-8) attend l'étiquette `go-déploiement` et sera consignée dans `doc/superpowers/verification-v3.md` (tableau « écran × appareil × thème »).

## Changements de la V3.4 : grandes polices

Version 3.4 (versionCode 7), plan `doc/superpowers/plan/app-v3.4.md`, tickets Linear VAO-7, VAO-8, VAO-10, VAO-11 (agent), VAO-6 et VAO-9 (dans cet ordre). Origine commune : au test de la V3.3, la Galaxy Tab S6 Lite a une police système réglée à 1,3, en gras, et plusieurs textes y sont coupés. Le Galaxy S25 (police 1,0) garde le rendu de la V3.3. **Aucun modèle de données ne change pour VAO-7, VAO-8, VAO-10 ni VAO-9** : ni l'agent, ni son API, ni la base SQLite. VAO-11 ajoute l'appareil à `/entities` et VAO-6 le lit (modèle de l'application : champs facultatifs) ; la base SQLite ne change pas. L'application reste en lecture seule, sans nouvelle dépendance.

### Grandes polices (règle commune)
Elle s'applique à tout texte ajouté ou modifié à partir de la V3.4, et à chaque correction de la série.

- **R1, aucun mot coupé au milieu.** Un libellé ou un identifiant d'un seul mot tient sur une ligne (`maxLines = 1`, `softWrap = false`), avec points de suspension (à la fin, ou au milieu pour un identifiant).
- **R2, l'information utile n'est jamais tronquée.** Une durée, une valeur ou un pourcentage n'est jamais la partie coupée : il passe en premier ou dans son propre texte.
- **R3, pas de largeur fixe pour un texte quand la place existe.** Largeur selon le contenu, avec un plafond (par exemple 50 % de la ligne).
- **R4, libellés de navigation sur une ligne.** Barre du bas et rail : la taille du libellé baisse seule (`TextAutoSize.StepBased`, fourni par Compose Foundation), de 12 sp jusqu'à 10 sp au plus petit, par pas de 1 sp. En dernier recours, points de suspension.
- **R5, contrôle.** Un aperçu Compose à l'échelle de police 1,3 pour chaque composant concerné, et un passage sur la tablette (police 1,3 en gras). Les zones tactiles restent d'au moins 48 dp.

### VAO-7 : libellés du rail et de la barre du bas
- `NavItem` (commun au rail et à la barre du bas) : libellé sur une ligne, centré, réduit automatiquement de 12 sp à 10 sp (R4), points de suspension en dernier recours. Plus de « Statistiqu » / « es » sur deux lignes.
- Le rail reste à 80 dp (norme Material 3), les éléments à 56 dp de haut ; les libellés ne sont pas raccourcis (pas de « Stats »).
- À la police 1,0, les libellés tiennent déjà à 12 sp : la barre du bas du S25 ne change pas.
- Aperçus « rail » et « barre du bas » à l'échelle 1,3, en clair et en sombre (R5).
- Version : versionName 3.4, versionCode 7, posés par VAO-7 (premier ticket de la série) ; « À propos » affiche 3.4. La vérification sur la tablette et le S25 est faite par le testeur.

### VAO-8 : liste Entités de la tablette
- Liste à **420 dp** en Expanded (`LIST_PANE_WIDTH_DP`, 380 dp en V3.3) : sur la tablette en paysage (environ 1 333 dp, rail de 80 dp), le détail garde plus de 600 dp.
- Ligne d'état sur **2 lignes au plus**, points de suspension à la fin (R2) : à 1,3 en gras, « Indisponible depuis 5 h 37 » s'affiche en entier. À 1,0 (S25), une ligne suffit : rendu inchangé.
- Identifiant d'un homonyme sur **sa propre ligne**, au-dessus de l'état, une seule ligne avec points de suspension au milieu (`TextOverflow.MiddleEllipsis`, R1). C'est le seul changement visible sur le S25.
- `ListRow` reçoit un paramètre facultatif `idLine` (nul par défaut) : Accueil, Statistiques, Réglages, Détail et panneaux ne changent pas. Le texte de la ligne vient de la fonction pure `entityRowText` (`ui/EntityRowText.kt`).
- Les noms longs restent sur une ligne avec points de suspension à la fin (R1) ; le nom complet est dans le détail.
- Aperçu Compose de la ligne d'entité à l'échelle 1,3, sur 380 dp, en clair et en sombre (R5). La vérification sur la tablette et le S25 est faite par le testeur.

### VAO-10 : ligne choisie de la liste Entités (tablette)
En Expanded, la ligne de l'entité affichée dans le détail a un fond `primaryContainer`. En V3.3, ses textes et sa pastille gardaient les couleurs d'une ligne ordinaire : en sombre, le pourcentage `error` et la pastille `errorContainer` se lisaient mal sur le bleu, et en clair comme en sombre la pastille d'une entité disponible (fond `primaryContainer`) disparaissait dans le fond de la ligne. Solution sans nouveau jeton de thème :
- **Textes de la ligne choisie en `onPrimaryContainer`** : nom, identifiant d'homonyme, état, pourcentage et « 60 jours ». C'est la paire Material de ce fond : contraste d'environ 12,6 pour 1 en clair (#041E49 sur #D3E3FD) et 7,0 pour 1 en sombre (#D3E3FD sur #0842A0), au-dessus de 4,5 pour 1.
- **Pastille cerclée** : sur la ligne choisie, `IconBadge` reçoit un liseré `surface` de 2 dp (paramètre facultatif `ring`, absent par défaut, taille totale inchangée). Ses couleurs ne changent pas (`errorContainer` / `onErrorContainer` pour une entité indisponible, `neutralChip` pour une lumière éteinte, `primaryContainer` / `primary` sinon) : le disque se détache du fond.
- **L'alerte reste repérable** : sur la ligne choisie, le pourcentage n'est plus rouge ; l'état indisponible passe par le texte « Indisponible depuis … » et par la pastille rouge cerclée. C'est l'usage Material d'une sélection.
- Les lignes non choisies ne changent pas. Le choix des couleurs vient de la fonction pure `entityRowInks` (`ui/EntityRowInks.kt`), traduite en jetons de `LocalAppColors` ; `pctColor` passe par la même table (`pctInk`). `ListRow` reçoit un paramètre facultatif `titleColor` (`onSurface` par défaut).
- Pas de ligne choisie en Compact : le S25 ne change pas. Aperçus clair et sombre de la ligne choisie (disponible et indisponible) à l'échelle 1,3 (R5) ; la vérification sur la tablette est faite par le testeur.

### VAO-6 : Entités, puce « Indisponibles » par défaut, filtres combinés, groupes par appareil
Analyse : commentaire « [BA] Analyse mise à jour » du ticket (variante B, regroupement par appareil Home Assistant ; filtres validés par l'utilisateur). Détail des règles au §Entités (points 3 et 4, ouverture et listes vides).
- **Ouverture sur « Indisponibles »** à chaque ouverture de l'onglet, sans puce de type ; « Aucune entité indisponible » quand il n'y en a pas.
- **Filtres combinés** : famille disponibilité (Toutes, Indisponibles · N, Disponibles · M) et famille type (Boutons, Volets, Détecteurs s'il en existe, trois autres types, Autres), une rangée, un séparateur. Fonctions pures `typeChips`, `matchesType`, `availabilityCounts`, `filterRows`, `toggleAvailability`, `toggleType` (`EntityModel.kt`).
- **Groupes par appareil** et **noms courts** (`groupRows`, `shortName`, `filterGroups`) ; repli par type quand `devices_known` est faux ou absent.
- **Modèle de l'application** : `Entity` gagne `deviceId` et `deviceName` (`device_id`, `device_name`, nuls par défaut), la réponse de `/entities` gagne `devicesKnown` (`devices_known`, faux par défaut) ; un agent ancien reste lu sans erreur.
- **Grandes polices** : la rangée de puces défile, rien n'y est coupé (R1) ; l'en-tête d'un groupe tient sur une ligne avec points de suspension (R1) ; aperçus à 1,0 et 1,3, clair et sombre (R5).
- Le S25 change (comportement voulu) : ouverture sur « Indisponibles », puces et groupes. La vérification sur le S25 et la tablette est faite par le testeur.

### VAO-9 : carte « Attributs » du Détail
En V3.3, le nom d'un attribut était plafonné à 140 dp, sur le S25 comme sur la tablette, sans limite de lignes : à 1,3 en gras, « supported_features » passait à la ligne au milieu du mot (« supported_featu / res ») et « Dernier changement » sur deux lignes, même dans un panneau de plus de 600 dp.
- **Largeur selon le contenu (R3)** : le nom, mesuré sur une ligne, prend la place dont il a besoin jusqu'à 50 % de la ligne (`ATTRIBUTE_LABEL_MAX_FRACTION`). La valeur prend le reste, alignée à droite, 3 lignes au plus avec points de suspension (R2).
- **Deux étages** : un nom plus large que 50 % de la ligne passe sur sa propre ligne (une ligne, R1 ; points de suspension à la fin s'il dépasse même la ligne entière), la valeur dessous, alignée à droite. Le choix vient de la fonction pure `attributeLayout` (`ui/EntityDetailLabels.kt`).
- S'applique aux deux listes de la carte (attributs connus et « Autres attributs ») ; libellés et ordre (V3.2-22) inchangés ; lignes d'au moins 44 dp (valeur V3.3).
- Sur le S25, les noms qui passaient à la ligne entre 140 dp et 50 % de la ligne tiennent maintenant sur une ligne : amélioration voulue. Aperçus à 1,0 et 1,3, clair et sombre (R5) ; la vérification sur la tablette et le S25 est faite par le testeur.

## Changements de la V3.5 : revue UI/UX du 11/12/2026

Version 3.5 (versionCode 8), plan `doc/superpowers/plan/app-v3.5.md`, tickets Linear VAO-17, VAO-16, VAO-18, VAO-19, VAO-20, VAO-21 puis VAO-30 (dans cet ordre), issus de la revue `doc/revues/2026-12-11-revue-ui-2.md` (ticket de trace VAO-15). Les règles « Grandes polices » R1 à R5 de la V3.4 s'appliquent. L'application reste en lecture seule, sans nouvelle dépendance ; l'agent ne change pas.


### VAO-16 : Accueil, premier lancement ? aucun agent configur? ?
- **?tat ? Aucun agent configur? ?** : quand l'adresse de l'agent est vide, la banni?re affiche un ?tat neutre (`Unknown`, fond `neutralChip`) avec le titre ? Aucun agent configur? ? et le d?tail ? Saisis l'adresse et le jeton dans R?glages ?, sans tenter d'appel r?seau. C'est un ?tat de s?curit? (la navigation r?elle ouvre R?glages au premier lancement sans config).
- **Bouton ? Ouvrir les r?glages ?** dans la banni?re, zone tactile d'au moins 48 dp : pr?sent pour l'?tat ? Aucun agent configur? ? et pour l'?tat ? Impossible de joindre l'agent ?.
- **Libell?s de la banni?re** (`HomeBanner.kt`) d?plac?s dans `strings.xml` (fonctions pures re?oivent un `UiStrings`) : aucun texte en dur dans le Kotlin.
- Aucun mod?le de donn?es ne change (ni l'agent, ni son API, ni la base SQLite, ni le mod?le de l'application).
### VAO-17 : Statistiques, cartes périmées lisibles
En V3.2 à V3.4, quand l'agent est injoignable et que des statistiques ont déjà été lues, toutes les cartes étaient affichées à 60 % d'opacité (`Modifier.alpha(0.6f)`) : en clair, le texte secondaire tombait à environ 3,2 pour 1 et le texte principal à environ 4,4 pour 1, sous le seuil de 4,5. Le bandeau du haut dit déjà que les données sont anciennes.
- **Plus d'opacité réduite sur les textes** : chiffres, libellés et notes gardent leurs couleurs normales (contraste de la V3.4, au moins 4,5 pour 1 en clair et en sombre). Les valeurs affichées sont celles de la dernière lecture, inchangées.
- **Bandeau inchangé** : « Données de 14:02 » et « Réessayer », au-dessus des cartes.
- **Pastille « périmé »** dans le titre de chaque carte (« Trafic descendant », « Disponibilité, jour par jour », « À surveiller (N jours) »), juste après le titre : texte 12/16 Medium `onSurfaceVariant` sur fond `neutralChip`, hauteur 28, rayon 8 (même forme que la pastille « % disponible », qui reste à droite). Contraste d'environ 8 pour 1 en clair (#444746 sur #E9EEF6) et 7 pour 1 en sombre (#C4C7C5 sur #2B2D30). Si la place manque (police 1,3), l'en-tête passe à la ligne au lieu de couper (R1, R2).
- **Seul le tracé de la courbe est atténué** : ligne, aire et point isolé à 50 % d'opacité (`Color.copy(alpha = 0.5f)`, `STALE_CURVE_ALPHA`) ; grille, étiquette d'axe et dates gardent leurs couleurs. Les bandes de jours ne changent pas.
- Le choix vient de la fonction pure `staleCardLook` (`ui/StaleCardLook.kt`). Données fraîches et changement de période (barre fine sous le sélecteur) : rendu de la V3.4.
- Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application). Aperçus de l'écran périmé à 1,0 et 1,3, clair et sombre (R5) ; la vérification sur le S25 et la tablette est faite par le testeur.
- Version : versionName 3.5, versionCode 8, posés par VAO-17 (premier ticket de la série) ; « À propos » affiche 3.5.

### VAO-18 : Entités, listes vides distinctes avec une sortie
En V3.4 (VAO-6), les deux messages de liste vide ne disaient pas quoi faire, et la recherche ne reprenait pas le terme saisi. Quatre cas, choisis par la fonction pure `emptyListMessage(total, filter, query)` (`EntityModel.kt`) :
- **Liste réellement vide** (`total == 0`) : « Aucune entité ne correspond », sans bouton, rendu inchangé.
- **Recherche sans résultat** (recherche non vide, espaces de bord ignorés) : « Aucune entité ne correspond à « terme » » avec le terme saisi, et un bouton « Effacer la recherche » qui vide le champ, ferme le clavier, retire le focus et remonte la liste. Ce cas passe avant le message de filtre.
- **« Indisponibles » sans recherche** : « Aucune entité indisponible pour l'instant », puce toujours cochée, et un bouton « Voir toutes les entités » qui remet « Toutes » (les deux familles de puces).
- **Autre filtre sans recherche** (« Disponibles », puce de type) : « Aucune entité ne correspond à ce filtre », même bouton « Voir toutes les entités ».
Les boutons sont des `TextButton` Material 3 aux couleurs du thème (`primary` sur le fond de l'écran ; contraste d'environ 6,1 pour 1 en clair et 10,8 pour 1 en sombre), zone tactile d'au moins 48 dp, libellé sur 2 lignes au plus ; le message occupe 3 lignes au plus avec points de suspension à la fin (R1, R2). Textes dans `strings.xml` (`entities_empty`, `entities_empty_search`, `entities_empty_unavailable`, `entities_empty_filter`, `entities_empty_show_all`, `entities_search_clear`). Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application). Aperçus clair et sombre à 1,0 et 1,3 (R5) ; la vérification sur le S25 et la tablette est faite par le testeur.

### VAO-19 : « Voir tout » de À surveiller ouvre la liste annoncée
Option (a) retenue. La carte « À surveiller » et la destination du lien parlent maintenant des mêmes entités.
- **Puce « Avec coupures · N »** dans la famille disponibilité d'Entités (avec Toutes, Indisponibles, Disponibles). Elle garde les entités dont `outage_count >= 1` sur la période et dont la disponibilité est connue (même règle que la carte). Le compteur suit la puce de type choisie, comme les autres compteurs de la famille.
- **Lien de la carte** : « Voir les N entités avec coupure » (N = total d'entités avec coupure sur la période, même règle que la carte, jamais plafonné aux cinq lignes de la carte), qui ouvre Entités sur la puce « Avec coupures » (sans type). Le compteur du lien égale celui de la puce ouverte. VAO-73 : les deux compteurs partent de la liste `/entities` actuelle de Home Assistant (source de vérité) ; une entité de l'historique seul, renommée ou supprimée côté HA, n'est plus comptée. Les lignes de la carte « À surveiller » restent celles de l'historique. Si `/entities` est illisible, le lien garde le total de l'historique (jamais 0 par défaut).
- **Ordre** : la liste Entités reste groupée par appareil ; la puce garantit le même ensemble que la carte, pas le même ordre.
- **Cas vide** : « Avec coupures » sans résultat tombe dans le message générique de filtre avec « Voir toutes les entités » (VAO-18).
- Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application). Aperçus clair/sombre à 1,0 et 1,3 (R5) ; la vérification sur le S25 et la tablette est faite par le testeur.

### VAO-20 : tablette, sélecteur et KPI moins étirés, panneau « Choisis une entité » plus utile
- **Sélecteur de période** (Statistiques, Expanded) : largeur bornée à 320 dp, aligné à gauche ; en Compact et Medium, toute la largeur comme avant.
- **Cartes de KPI** (Accueil, Expanded) : les deux cartes (« Disponibilité de la box », « Trafic moyen ») ont une largeur bornée à 320 dp ; en Compact et Medium, rendu inchangé.
- **Panneau droit vide** (Entités, Expanded, sans entité choisie) : icône de liste, titre « Choisis une entité », ligne « N entités · M indisponibles » calculée sur la liste affichée (puces et recherche), et bouton « Voir les indisponibles » (zone tactile >= 48 dp) qui coche « Indisponibles » sans type. En Compact/Medium, aucun panneau droit (comportement inchangé).
- Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application). Aperçus clair/sombre à 1,0 et 1,3 (R5) ; la vérification sur le S25 et la tablette est faite par le testeur.

### VAO-22 : Accueil, expliquer les « — » des KPI et rendre les cartes cliquables
- **Légende d'état** sous le chiffre de chaque carte de KPI : « Statistiques indisponibles » quand `/stats` a échoué (`Unavailable`, `Unreachable`, `Unauthorized`) ou qu'aucun chiffre n'est arrivé, « En attente de l'agent » pendant le chargement (`Loading`). Rien quand les chiffres sont présents : aucune légende parasite.
- **Cartes cliquables** : toute la carte ouvre Statistiques, avec un chevron à droite du libellé (même affordance que la ligne Freebox), en Compact, Medium et Expanded.
- **TalkBack** : la carte est un seul élément (`clearAndSetSemantics`) dont la description est « titre, valeur, état » ; l'état est omis s'il n'y en a pas (fonction pure `kpiCardDescription`, `ui/KpiCaptionModel.kt`, testée dans `KpiCardA11yTest`).
- Le choix du texte d'état est la fonction pure `kpiCaption(StatsUiState)`, testée d'abord (`KpiStateTest`).
- Aucun modèle de données ne change (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application). Aperçus clair/sombre à 1,0 et 1,3 (R5) ; la vérification sur le S25 et la tablette est faite par le testeur.

## Changements de la V3.6 : appareils suivis et inventaire réseau

Version 3.6 (versionCode à fixer dans le premier ticket de la série), plan `doc/superpowers/plan/app-v3.6.md`, tickets Linear **VAO-50 → VAO-52 → VAO-51**, dans cet ordre ; VAO-51 et VAO-52 ne sont jamais développés en parallèle (mêmes fichiers agent, deux migrations). Maquette de travail : `doc/superpowers/maquettes/V3.6_maquette_reseau_et_appareils.html`. Les règles « Grandes polices » R1 à R5 de la V3.4 s'appliquent. L'application reste en lecture seule et sans nouvelle dépendance.

### VAO-50 : composants Meross dérivés de Home Assistant
- Un composant par appareil Meross déjà connu de Home Assistant, code `meross:<entity_id>`, sans connecteur direct.
- Historique de disponibilité dans `component_outages`, motif de fermeture `device_removed` ajouté à la migration v3 (`user_version = 3`).
- Ces composants ne comptent pas dans la bannière d'Accueil : depuis V3.6, celle-ci ne compte que Freebox, Home Assistant et Agent (PC) (3 composants). Appareils Tapo reste visible dans la carte mais hors décompte.

### VAO-52 : section « Appareils » fusionnée sur l'Accueil
- Décision utilisateur du 14/12/2026 : **fusionner les sections « Composants » et « Appareils » en une seule section intitulée « Appareils »**. Le détail de l'Accueil (point 4) fait foi.
- Une seule carte : quatre lignes d'infrastructure puis la ligne « Suivis » (VAO-50 inclus), avec chevron ; aucun bloc séparé, aucune liste de N appareils sur l'Accueil. VAO-68 : à 0 appareil suivi (agent joignable), la ligne dit « Aucun appareil suivi » (`followedRowSubtitle` dans `ui/FollowedRowModel.kt`) ; l'agent injoignable garde le décompte en cache. VAO-86 (17/12/2026) : la pastille d'état de cette ligne est retirée ; `followedRowDot` reste dans `FollowedRowModel.kt`, plus appelé par l'UI mais conservé car couvert par `FollowedRowModelTest` (test suivi immuable).
- La ligne ouvre un écran plein « Appareils » : groupes par catégorie, pires d'abord, pourcentage sur 60 jours, états vide et erreur.
- Statistiques : groupe « Appareils · N · X % » replié par défaut, après les quatre composants d'infrastructure. Sur tablette en paysage, liste à gauche et détail à droite.
- Domaines suivis : `media_player`, `camera`, `cover`, `climate`, `vacuum`, `alarm_control_panel`, `lock`, `fan` ; exclus `device_tracker`, `sensor`, `binary_sensor`, `switch`, `light`.
- Code composant `ha:<device_id>` ; entité principale par domaine, repli « au moins une entité répond » ; `unavailable` prolongé deux cycles ouvre une coupure, le retour la ferme immédiatement, `device_removed` clôt un appareil retiré.
- Aucune alerte dans ce ticket. Aucun modèle d'application nouveau : la section « Appareils » dérive des composants `ha:` reçus dans `/status` et `/stats/components`.
- Bannière : décompte et niveau global limités à Freebox, Home Assistant et Agent (PC) (**3 composants**). Les lignes Appareils Tapo, Meross et les appareils suivis n'y entrent pas ; Tapo garde sa pastille dans sa propre ligne.

### VAO-51 : inventaire réseau
- Carte « Réseau » sur l'Accueil, à part de la section « Appareils », ouvrant un écran plein (pas de cinquième onglet).
- Client LAN et baux DHCP de la Freebox, droits Réseau/DHCP activés par l'utilisateur, jeton inchangé ; aucune adresse IP ni nom d'appareil réel dans le code, les tickets ou les captures.
- Schéma v4 (`user_version = 4`) : `network_devices` et historique via `component_outages` (`net:<mac>`) ; route `/network` sans adresse IP.
- « Inconnu » quand aucun nom d'hôte n'est disponible ; absent plus de 7 jours hors décompte, purge à 65 jours ; rapprochement MAC puis nom normalisé.
- Alerte sur tout nouvel appareil avec nom ; MAC localement administrées exclues ; une notification par cycle, jamais deux fois la même MAC.
- Depuis VAO-69, les appareils hors ligne ne sont ni affichés ni comptés sur l'écran Réseau ni sur la carte Scan de l'Accueil ; `/network` les renvoie toujours.
- V3.7 (VAO-57) : la carte « Réseau » séparée devient une rangée « Scan » dans la carte « Appareils » (voir « Changements de la V3.7 »).
- VAO-67 (écart G3 de la revue du 16/12/2026) : champ de recherche prévu à la maquette (planche 3) ajouté à cet écran, entre le résumé et les puces : même composant `SearchField` (`ui/Components.kt`, partagé avec Entités) — 56 dp, rayon 28, fond `neutralChip`, texte d'aide « Rechercher parmi N appareils » sur une ligne (points de suspension en fin, R1/R5 à la police 1,3), N = nombre d'appareils de la liste avant filtre/recherche. Filtrage pur `filterNetworkDevices` (`NetworkModel.kt`) : la requête repliée (minuscules sans accents, `fold` partagé avec `EntityModel.kt`) doit apparaître dans le nom replié ou le constructeur (`vendor`) replié, combinée à la puce active (Tous, Nouveaux, Filaire, Wi-Fi) et dans l'ordre habituel (nouveaux, hors ligne, nom) ; requête vide ou blanche = liste de la puce. Croix « Effacer la recherche » (48 dp) dès que le champ n'est pas vide : vide le champ, ferme le clavier, retire le focus et remonte la liste (un changement de puce ou de recherche remonte aussi la liste). Liste vide : sans recherche, « Aucun appareil à afficher » inchangé ; avec un terme sans résultat, même puce cochée, « Aucun appareil ne correspond à « terme » » (terme aux bords retirés, 3 lignes au plus) et un bouton « Effacer la recherche » (zone tactile ≥ 48 dp) qui vide le champ, ferme le clavier et remonte la liste. Le résumé garde le total de l'inventaire (`counts`, inchangé par la recherche) ; aucune donnée nouvelle côté agent (`name`/`vendor` déjà dans `/network`), aucune adresse affichée.

### VAO-53 : statut global limité aux 3 composants
- Le décompte, le niveau, le titre, le détail et la fraîcheur de la bannière d'Accueil ne portent que sur Freebox, Home Assistant et Agent (PC) (3 composants) ; Tapo, Meross, `ha:` et `net:` ne modifient ni le titre, ni le niveau, ni le décompte.
- « Données périmées » calculée sur les 3 composants comptés uniquement.
- La branche Tapo de `singleDownTitle` ne sert plus à la bannière ; `tapoChipText` et `strings.tapoDown` restent utilisés par la ligne Appareils Tapo.

## Changements de la V3.7

Version 3.7 (versionCode 12), plan `doc/superpowers/plan/app-v3.7.md`, tickets Linear **VAO-57 → VAO-60 → VAO-56 → VAO-55** (ordre demandé). Les règles « Grandes polices » R1 à R5 de la V3.4 s'appliquent. L'application reste en lecture seule et sans nouvelle dépendance.

### VAO-57 : rangée Scan dans la section « Appareils » (périmètre VAO-59)
- La carte unique « Appareils » contient désormais, dans cet ordre (`homeCardRows` dans `ui/HomeCardRows.kt`) : Freebox, Home Assistant, Appareils Tapo, Agent (PC), **Scan** (« N appareils connectés », chevron, ouvre l'écran Réseau), puis « Appareils suivis » en dernier.
- Le titre de section « Scan » séparé et sa carte disparaissent, en Compact comme en Expanded (tablette paysage : la section reste dans la colonne de droite).
- VAO-59 est dans la corbeille Linear ; le développement est tracé sous VAO-57. Aucun modèle de données ne change.

### VAO-60 : application renommée « VaoHome_IA »
- `app_name` (lanceur/icône) et `home_title` (barre de l'Accueil) : « VaoHome_IA ». `applicationId` inchangé : les réglages saisis (adresse, jeton, thème) sont conservés.
- Aucun modèle de données ne change.

### VAO-56 : statistiques de l'agent dans Statistiques
- `/stats/components` inclut le composant `agent` (4e rangée d'infrastructure) : disponibilité, bande de jours et note de coupures dans « Disponibilité, jour par jour », sur la période choisie (7/30/60 jours). Android l'affiche déjà via `groupStatsComponents` (aucun changement structurel).
- Pas de carte de trafic/vitesse pour l'agent : aucun échantillon ne le concerne.

### VAO-55 : état de l'agent dans la rangée Scan
- `/status` : le composant `agent` expose en option `agent_status` (`ok`/`error`/`offline`), `agent_last_success` et `agent_last_seen` (epoch, secondes), absents chez un agent plus ancien. Table `agent_status` (schéma v5) corrigée et relue.
- La rangée Scan ajoute l'état agent à son sous-titre (« Agent : en ligne · Dernier succès il y a 5 min », fonction pure `agentStatusText`) ; sans données, la synthèse réseau seule s'affiche.
- VAO-66 : la composition affichée du sous-titre (`scanRowSubtitle` dans `ui/ScanSubtitleModel.kt`) retient la forme courte « Agent : en ligne · il y a 5 min » (ancienneté du dernier succès conservée, libellé « Dernier succès » retiré) et lie les syntagmes par des espaces insécables (synthèse comptée, « Agent : », état, « il y a … » durée comprise) : plus aucune césure au milieu des syntagmes ni mot orphelin en fin de ligne, sur 2 lignes au plus. `agentStatusText` (VAO-55) est inchangée ; aperçu Compose de la rangée à la police 1,3 (412 dp, clair et sombre).

## Changements de la V3.8

Version 3.8 (versionCode 13), plan `doc/superpowers/plan/app-v3.8.md`, ticket Linear VAO-71 (urgent). Base de référence : la version installée sur le Galaxy S25 (3.7, versionCode 12, `feat/v3.7` après le merge de VAO-20), dont la page d'accueil fait foi. L'application reste en lecture seule, sans nouvelle dépendance. **Aucun modèle de données ne change** (ni l'agent, ni son API, ni la base SQLite, ni le modèle de l'application).

### VAO-71 : rangée « Réseau » sur l'Accueil
- La rangée d'inventaire réseau de la carte « Appareils » est titrée « **Réseau** » (`home_network` dans `strings.xml`) au lieu de « Scan » ; elle est ainsi alignée sur le titre de son écran de destination, déjà « Réseau » (`network_title`, inchangé).
- Sous-titre (synthèse réseau et état agent de VAO-55), pastille, chevron, ordre des rangées et destination sont inchangés. Les noms internes (`HomeCardRow.Scan`, commentaires, tests existants qui nomment la rangée) ne changent pas : seul le libellé visible change.
- Historique : VAO-54 avait renommé la cellule « Réseau » en « Scan » ; VAO-57 l'avait intégrée comme rangée « Scan » dans la carte « Appareils » ; VAO-71 revient à « Réseau » sur décision de l'utilisateur du 16/12/2026, pour la version 3.8.
- Version : versionName 3.8, versionCode 13 ; « À propos » affiche 3.8. La vérification sur le Galaxy S25 et la tablette est faite par le testeur.

### V3.8.1 : correctifs de version
- Version 3.8.1 (versionCode 14) : réintègre dans la branche de version les correctifs déjà livrés sur `main`, absents de la 3.8 - VAO-69 (les appareils hors ligne ne sont ni affichés ni comptés sur l'écran Réseau ni sur la carte de l'Accueil) et VAO-63 (la rangée « Agent (PC) » de l'Accueil ouvre Statistiques comme Freebox).
- La recherche de l'écran Réseau compte les seuls appareils en ligne, comme la liste et le résumé.
- Aucun modèle de données ne change ; l'application reste en lecture seule.

### VAO-72 : nom affiché « CAIA »
- « CAIA » remplace « VaoHome_IA » comme nom affiché (lanceur et Accueil) ; identifiant de package `fr.maison.reseau` inchangé, les réglages saisis sur les appareils sont conservés.
- Aucun modèle de données ne change.

### VAO-26 : une seule période 7/30/60 partout
- La période choisie dans Statistiques (`rememberSaveable` dans `MainNav`, 60 jours par défaut) est la seule de l'application : elle part vers `/stats/components`, `/stats/box`, `/stats/entities` (liste des Entités, carte « À surveiller ») et `/stats/entities/{id}` (Détail). Elle survit à la rotation et au retour du Détail.
- Libellés dynamiques : « N jours » sous le pourcentage d'une ligne d'Entités, « Disponibilité sur N jours » dans le Détail (carte et panneau d'un jour), « Aucune coupure sur N jours », bande et coupures calculées sur N jours.
- `PeriodModel.kt` (pur, testé) : `DEFAULT_PERIOD` (60), `clampPeriod(days, keepDays)` (plus grand choix 7/30/60 sous `keep_days`) et `periodLabel(days)`. L'agent plafonne `days` et renvoie la valeur effective : le sélecteur s'y cale.
- Aucun changement côté agent ; l'application reste en lecture seule.

### VAO-30 : Entités, puce de type cochée visible et séparateur lisible
- La rangée de puces d'Entités défile automatiquement vers la puce de type cochée : à la sélection et à chaque reconstruction de l'écran (donc au retour du Détail). Fonction pure `typeChipIndex(type, chips)` (`EntityModel.kt`) : position de la puce cochée après « Toutes », les puces de disponibilité et le séparateur ; rangée en `LazyRow` (`rememberLazyListState`, `animateScrollToItem`), aucune nouvelle dépendance.
- Le séparateur des deux familles utilise le jeton `outline` au lieu d'`outlineCard` ; aucune couleur en dur dans l'écran.
- Zones tactiles des puces inchangées (VAO-24 s'en occupe). Aucun modèle de données ne change ; l'application reste en lecture seule.
- La vérification sur le Galaxy S25 et la tablette (police 1,0 et 1,3) est faite par le testeur.

## Changements de la V3.9 : suivis par entité (VAO-76)

Décisions utilisateur des 16-17/12/2026 ; maquette validée doc/superpowers/maquettes/V3.8_maquette_suivis_entites_v3.html ; plan doc/superpowers/plan/vao-76-plan.md.

- **Suivi par entité, par appareil** : dans la bannière du Détail, à côté de l'état, bloc icône (œil / œil barré) + libellé sous l'icône (« Suivi », « Non suivi », « Échec »), 11 sp, cible ≥ 48 dp, TalkBack en nœud fusionné (nom stable + état). Chaque appareil Android a sa propre sélection ; l'identifiant est un UUID généré au premier lancement et stocké localement. Rien n'est partagé entre appareils.
- **Stockage côté agent** : table kv existante, une clé par appareil (ollowed:<device_id>, liste JSON triée d'entity_id). Aucune migration de schéma.
- **API** : GET /followed et PUT /followed, en-tête X-Device-Id obligatoire (400 device_id_required / invalid_device_id), jeton bearer habituel, corps {"entity_ids": [...]}. C'est la seule exception à la lecture seule : l'app peut guider l'agent pour la sélection des suivis.
- **Collecte** : dès qu'au moins une sélection existe, le cycle de l'agent n'enregistre que l'union des entités suivies (et les composants ha:/meross: correspondants). Aucune clé de sélection garde le comportement historique ; dès qu'une sélection existe, même vide (`PUT []`), seule son union est enregistrée : une désélection totale arrête la collecte.  Une entité disparue de Home Assistant est retirée automatiquement de toutes les sélections, jamais sur une réponse HA vide ni quand HA est injoignable.
- **Écrans** : ligne d'Accueil « Suivis » (compteurs de la sélection de cet appareil), écran « Suivis » (vide par défaut, « Parcourir les entités », groupes par appareil), groupe « Appareils » des Statistiques limité aux appareils suivis.
- **Hors périmètre** : puce et marqueur « Suivies » dans la liste Entités ; l'ancien écran « Appareils suivis » (Devices) reste sans entrée.

### VAO-90 : Réseau, IP/MAC, icône, nom, pièce et type de connexion
Décisions utilisateur des 17/12/2026 ; maquette validée doc/superpowers/maquettes/V3.9_maquette_reseau_ip_icones_pieces_v2.html ; plan doc/superpowers/plan/vao-90-plan.md.

- **IP/MAC** : seule l'IPv4 (jamais IPv6) est collectée auprès de la Freebox (LAN + baux DHCP, le bail DHCP prime sur l'adresse LAN) et du Deco, puis rangée dans la table kv existante par MAC (`net_ip:<mac>`) ; la MAC est exposée explicitement par l'API. IP dans la liste (monospace), MAC dans le détail. Un sondage sans adresse garde la dernière valeur connue, et l'IP survit au redémarrage de l'agent.
- **Personnalisation** commune à tous les appareils Android, propre à chaque agent : un JSON par MAC en kv (`net_profile:<mac>`) avec `custom_name` (≤ 40 caractères, vide = nom automatique), `icon`, `room`, `custom_link` ; supprimée avec l'appareil à la purge (65 jours). Aucune nouvelle table ni colonne (le schéma documenté reste identique).
- **API** : `GET /network` ajoute `mac`, `ip`, `custom_name`, `icon`, `room`, `custom_link` (`name` reste le nom automatique, `link` la détection). `PUT /network/devices/{mac}` (corps partiel, `null` efface) répond 200 avec le profil, 400 `invalid_mac`/`invalid_profile`, 404 `device_not_found`, 401 sans jeton, 503 sans callback câblé. `GET /stats/components/{id}` donne le détail d'un composant `net:<mac>` (présence, coupures, jours), 404 `component_not_found`.
- **Écrans** : liste groupée par pièce (« Nouveaux venus » en tête, pièces triées par libellé, « Sans pièce » en dernier), puces à compteurs sur la valeur effective, IP en monospace ; détail plein écran sur téléphone ou panneau droit sur tablette (deux panneaux pleine largeur), présence 30/60 jours et dernières coupures ; feuille « Modifier l'appareil » (icône, nom, pièce, type de connexion) dont les saisies sont conservées en cas d'échec d'envoi.
- **Type de connexion** : `custom_link` ∈ {`wired`, `wifi`, `other`} stocké à part ; `link` (détection) n'est jamais réécrit ; « Autre » n'est jamais produit par la détection ; les compteurs Filaire/Wi-Fi portent sur la valeur effective.
- **Replis** : icône ou pièce inconnue → routeur / « Sans pièce » sans effacer la valeur stockée ; IP vide → « Inconnu » ; appareil hors ligne → « dernière adresse connue » ; type personnalisé inconnu → « Autre ».
- **Version** : 3.9 (versionCode 15) ; « À propos » affiche 3.9.
- **Hors périmètre** : IPv6, bouton copier, masquage, réapparition des appareils personnalisés hors ligne (VAO-69), édition de la liste des pièces et du catalogue d'icônes.
