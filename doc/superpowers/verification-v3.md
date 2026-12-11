# Vérifications V3 sur le téléphone

Pas d'émulateur sur le PC de développement : les contrôles visuels sont à faire par l'utilisateur, par rapport aux planches de la maquette.

## V3-3 : icône B

- [ ] Écran d'accueil : icône en carré arrondi (ou la forme du lanceur), dégradé turquoise vers bleu, ondes discrètes en haut à droite, façade grise avec bande rouge, pastille Wi-Fi blanche en haut à droite, ombre sous la maison. Rien n'est rogné.
- [ ] Lanceur en masque rond : la maison et la pastille restent entières (si un coin de l'ombre ou de la maison est rogné, réduire l'échelle du groupe extérieur dans `ic_launcher_foreground.xml`).
- [ ] Icônes thématiques (Android 13+, Réglages, Fond d'écran et style) : silhouette de la maison avec la pastille Wi-Fi, une seule couleur.
- [ ] Nom sous l'icône : « Réseau maison ». Version de l'application : 3.0 (3).

Contrôles communs à tous les écrans, à faire en clair puis en sombre (Réglages > Apparence, ou le thème du téléphone en mode Système), sur un écran de 390 dp de large. Chaque section ci-dessous se compare à la planche correspondante de la maquette ; le mode sombre n'est pas dans la maquette, il suit les jetons du thème.

## Accueil

- [ ] Clair puis sombre : barre du haut « VaoHome » avec Actualiser et Plus d'options (Réglages dans le menu) ; bannière d'état avec pastille VPN ; deux cartes (disponibilité de la box sur 30 jours, débit moyen sur 7 jours) ; liste « Composants » ; barre du bas de 80 dp, onglet Accueil actif.
- [ ] Textes lisibles (contraste) sur fond clair comme sombre ; rien n'est rogné derrière la barre de statut ni la barre de navigation.
- [ ] Écart connu : bannière « Données périmées » quand le dernier contrôle date de plus de 5 min ; elle n'est pas dans la maquette.
- [ ] Écart connu : le sous-titre de la bannière et le texte de la pastille VPN utilisent `onOkContainer` (maquette #194D2B) ; les sous-titres des cartes de valeur utilisent `onSurfaceVariant` (maquette #5F6368).
- [ ] Accueil, agent injoignable sans données en cache : les quatre composants s'affichent avec « Inconnu » et « — » ; jeton refusé : bouton « Ouvrir les réglages ».
- [ ] Écart connu : jeton `warning` (alerte) absent de la maquette ; teinte choisie pour la lisibilité dans chaque thème.

## Statistiques

- [ ] Clair puis sombre : sélecteur de période (coche sur le choix actif), carte de vitesse avec courbe, Moyenne / Minimum / Maximum, bande « Disponibilité, jour par jour ».
- [ ] Écart connu : dates de l'axe au format « 12 oct. » (la maquette les montre de la même façon, mais les dates réelles changent chaque jour).

## Entités

- [ ] Clair puis sombre : recherche, puces de filtre (Toutes, Indisponibles), groupes par type avec compteur, lignes de 64 dp avec la disponibilité en pourcentage sur « 60 jours » (sans bande).
- [ ] Écart connu : puces de type limitées aux 4 premiers types, plus « Autres ».

## Détail

- [ ] Clair puis sombre : barre avec flèche Retour, carte de disponibilité sur 60 jours, « Dernières coupures » (Voir tout / Réduire), attributs.
- [ ] Écart connu : la raison de fin de coupure s'affiche après la durée (« revenue », « agent arrêté pendant la coupure », « entité supprimée »).
- [ ] Statistiques absentes (agent injoignable, plus ancien ou sans /stats) : à la place des cartes de disponibilité et de coupures, une carte « Statistiques indisponibles » avec un bouton « Réessayer » qui relance le chargement. Jeton refusé (401) : « Jeton refusé : vérifiez le jeton dans les réglages » avec un bouton « Ouvrir les réglages ».

## Réglages

(Écran absent de la maquette : il suit les composants communs.)

- [ ] Clair puis sombre : barre « Réglages » avec flèche Retour, pas de barre du bas ; blocs dans l'ordre Apparence, Connexion à l'agent, À propos.
- [ ] Apparence : carte « Thème » avec icône lune et la valeur actuelle en sous-titre ; sélecteur Système / Clair / Sombre, coche sur le choix actif ; un appui change le thème tout de suite et le choix survit à un redémarrage de l'application.
- [ ] Connexion à l'agent : une adresse invalide affiche l'erreur ; l'adresse d'exemple est 192.0.2.10 ; le jeton est masqué ; Enregistrer ramène à l'écran d'origine.
- [ ] À propos : « Version 3.0 ».
- [ ] Premier lancement (données de l'application effacées) : Réglages s'ouvre sans flèche Retour et le geste Retour quitte l'application sans mener à l'Accueil.

## Icône

- [ ] Voir « V3-3 : icône B » en haut de ce fichier (lanceur, masque rond, icône thématique, nom, version).
