# Application Android de suivi du réseau maison : conception

Brouillon à approuver, 10 décembre 2026.

## Intention

Pouvoir, depuis son téléphone Android personnel, voir l'état de son réseau maison (Freebox, Home Assistant sur Raspberry, appareils wifi Tapo) et être prévenu quand Home Assistant reste hors ligne plus d'une heure. Plus tard, ajouter des contrôles et des ordres, avec Google Gemini.

L'application est pour une seule personne, installée à la main (APK). Elle complète l'outil déjà prévu sur le PC Windows (icône dans la barre des tâches, page de détails).

## Buts

- Consulter l'état du réseau en lecture seule, à travers l'OpenVPN de la Freebox.
- Recevoir une alerte quand Home Assistant est hors ligne depuis plus d'une heure, même si le VPN du téléphone est coupé.
- Construire une API qui pourra accueillir des commandes plus tard, sans être refaite.
- Enregistrer l'état de chaque composant dans une base de données pour des statistiques plus tard, avec une purge automatique des données anciennes.
- Afficher, dans une fenêtre de détail à part, l'état et les informations d'un maximum d'entités de Home Assistant.

## Hors périmètre de la première version

- Les ordres, les contrôles et Google Gemini.
- Un accès depuis internet, des comptes, une publication sur le Play Store, une version iPhone.
- Un widget ou une tuile de réglages rapides (possibles plus tard, c'est une des raisons du choix d'une application native).
- Un écran ou des calculs de statistiques : la première version enregistre l'historique sans l'exploiter.
- L'historique des entités de Home Assistant : la fenêtre de détail montre leur valeur actuelle seulement.

## À éviter, même si techniquement ça marche

- Afficher « tout va bien » alors que le VPN est coupé ou que les données sont périmées.
- Envoyer des alertes en boucle.
- Rendre l'API joignable depuis internet.
- Mettre des secrets (jeton Home Assistant, accès Freebox) dans l'APK.

## Contraintes données par la personne

- Le serveur OpenVPN est sur la Freebox.
- Home Assistant tourne sur un Raspberry dédié.
- Le PC Windows et la Freebox restent allumés 24 h/24. L'agent tourne sur le PC.
- Les appareils Tapo sont déjà dans Home Assistant.
- L'alerte passe par un relais extérieur, pas par le VPN seul.

## Approches étudiées

**Forme de l'application.** A : un APK qui enveloppe la page web de l'agent, avec une seule interface mais peu de fonctions Android. B : un APK natif qui interroge une petite API, plus fluide (notifications locales, widget possible) mais deux interfaces à maintenir. C : déplacer l'agent sur le Raspberry, écartée parce qu'un agent hébergé sur la machine qu'il surveille ne peut pas signaler qu'elle est tombée. **Choix de la personne : B.**

**Transport de l'alerte.** Option 1 : relais extérieur (ntfy, Telegram), reçue partout sans VPN, le message ne contient que « Home Assistant est hors ligne depuis 1 h ». Option 2 : tout par le VPN, rien ne sort de la maison, mais le VPN doit rester actif en permanence. **Choix de la personne : option 1.**

## Conception

**Décidé par la personne**

- Application Android native (APK, usage personnel) qui interroge une API de l'agent à travers le VPN.
- Première version en lecture seule.
- Alerte si Home Assistant est hors ligne depuis plus d'une heure, envoyée par un relais extérieur.
- L'agent enregistre l'état des composants dans une base de données pour des statistiques plus tard, avec une purge des données historisées tous les deux mois.
- Une fenêtre de détail à part affiche l'état du plus grand nombre possible d'entités de Home Assistant.

**Mes choix, à corriger**

- L'agent est un service Windows qui interroge Home Assistant, la Freebox et les appareils Tapo à intervalles réguliers (environ une minute).
- L'API est en JSON, n'écoute que sur le réseau local (donc joignable par le VPN) et demande un jeton simple, saisi une fois dans l'application.
- Écran principal : une ligne par élément (Freebox avec débit, Home Assistant, appareils Tapo en ligne sur le total, agent), l'heure de la dernière mise à jour, et un toucher sur une ligne ouvre le détail.
- Si le VPN est coupé ou si l'agent ne répond pas, l'application l'affiche clairement. Les données de plus de cinq minutes sont grisées.
- Alertes : c'est l'agent qui compte. Home Assistant est considéré hors ligne après plusieurs contrôles ratés d'affilée, l'alerte part à 60 minutes continues, un seul message « Home Assistant est de nouveau en ligne » part au retour, et aucun rappel entre les deux.
- Relais : ntfy, avec un nom de canal secret et aléatoire. L'alerte s'affiche grâce à l'application ntfy installée sur le téléphone, notre APK n'a donc pas besoin de gérer les notifications poussées elle-même.
- Base de données : SQLite, un fichier sur le PC, avec une ligne par contrôle (composant, état, mesures comme le débit, heure). Je lis « purge tous les deux mois » ainsi : on garde les deux derniers mois, et une purge quotidienne supprime ce qui est plus ancien. À corriger si l'idée était de vider tout l'historique tous les deux mois.
- Fenêtre de détail : on l'ouvre en touchant la ligne Home Assistant de l'écran principal. Elle liste toutes les entités de Home Assistant, groupées par type (lumières, capteurs, interrupteurs, etc.) avec une recherche. Un toucher sur une entité montre son état, son unité, ses attributs et l'heure de son dernier changement. Lecture seule : rien ne peut être modifié depuis cet écran.
- L'agent lit les entités par l'API de Home Assistant (jeton d'accès longue durée) et les remet à l'application par sa propre API. La liste complète peut compter plusieurs centaines d'entités : l'application la charge à l'ouverture de la fenêtre, pas à chaque rafraîchissement de l'écran principal.

## Limites connues

- Si le PC est éteint, plus de surveillance et plus d'alerte.
- Si la Freebox tombe, le VPN tombe avec elle : l'application dira seulement « injoignable », sans la cause. Un point de vue extérieur à la maison pourrait être ajouté plus tard.
- Le relais ntfy est un service tiers (ou à héberger soi-même plus tard).
- Après la purge, les statistiques ne portent que sur les deux derniers mois. Garder des moyennes quotidiennes plus longtemps serait possible, mais n'est pas prévu.

## Laissé au constructeur

- Langage et bibliothèques de l'application (Kotlin attendu), version minimale d'Android.
- Format exact de l'API et de l'authentification, comme service Windows.
- Les appels à la Freebox (autorisation de l'API, mesure du trafic) et à Home Assistant (jeton d'accès longue durée).
- Le nombre de contrôles ratés qui déclenche « hors ligne », et la fréquence exacte de collecte.
- Le schéma de la base et la méthode de purge.
- La façon de lire les entités de Home Assistant (appels périodiques ou flux d'événements) et leur mise en cache dans l'agent.
