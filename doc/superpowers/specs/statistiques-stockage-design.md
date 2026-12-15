# Statistiques de disponibilité : conception du stockage (v2, partie 1)

Approuvé le 10 décembre 2026.

## Intention

Pouvoir voir, sur deux mois, l'évolution de trois choses : la disponibilité des composants surveillés (Home Assistant, appareils Tapo), la disponibilité de la box et ses vitesses de connexion, et la disponibilité des entités de Home Assistant.

Cette première partie couvre ce que l'agent enregistre, comment il calcule les statistiques et l'API qui les expose. L'icône, l'interface améliorée, les indicateurs et les écrans de statistiques de l'application feront l'objet d'une deuxième conception, qui s'appuiera sur l'API définie ici.

## Buts

- Calculer, sur une fenêtre allant jusqu'à deux mois, pour chaque composant, pour la box et pour chaque entité : le pourcentage de disponibilité, le nombre de coupures, leur durée totale et la plus longue.
- Pour la box : la série des vitesses (trafic en cours et débit de la ligne), avec moyenne, minimum et maximum par jour.
- Garder la base compacte : enregistrer les changements d'état, pas chaque contrôle.
- Exposer le tout en lecture seule par l'API de l'agent.

## Hors périmètre

- L'application (interface, icône, écrans) : deuxième conception.
- Une conservation au-delà de deux mois, des moyennes sur de longues périodes, un export.
- Des alertes basées sur ces statistiques ou sur les entités.
- Reconstituer l'historique d'avant la v1, hors la conversion des données déjà enregistrées.

## À éviter, même si techniquement ça marche

- Compter comme « disponible » ou « en panne » une période où l'agent ne tournait pas (PC éteint) : les pourcentages se calculent sur le temps réellement observé.
- Laisser une coupure ouverte indéfiniment après l'arrêt de l'agent.
- Compter des centaines d'entités en panne quand c'est Home Assistant lui-même qui ne répond pas.
- Compter un état « unknown » comme une panne.
- Casser l'alerte Home Assistant de la v1 (son état dans la table `kv` ne change pas) ou l'écran d'état (`/status`).

## Contraintes

Données par la personne :

- Deux mois d'évolution, avec des statistiques de disponibilité sur les composants Home Assistant, sur la box avec ses vitesses de connexion, et sur les entités Home Assistant.
- Approche choisie : ne stocker que les changements d'état (intervalles), pour les composants et les entités.

Issues du code existant (agent Python, dépôt `reseau-maison`) :

- SQLite. Table `checks` : une ligne par contrôle de composant (composant, ok, détail, mesures en JSON, heure UTC en texte de largeur fixe). Table `kv` : état de l'alerte. Méthodes `record`, `latest`, `purge_older_than`, `get_kv`, `set_kv`.
- Un contrôle par minute ; purge nocturne ; API FastAPI protégée par jeton (`/status`, `/entities`) ; l'écran principal lit `latest()`.
- Composants : `freebox`, `home_assistant`, `tapo`, `agent`. Entités lues par `/api/states` de Home Assistant.

## Approches étudiées

**A. Compléter l'existant.** Garder `checks` et ajouter une table de coupures pour les entités seulement. Moins de code et rien à réécrire ; recommandée par moi.

**B. Tout en intervalles.** Ne stocker que les changements d'état, pour les composants comme pour les entités. Le plus compact et le plus exact en durées ; en contrepartie : il faut réécrire ce qui marche, la trace brute minute par minute disparaît, et les vitesses demandent une table à part. **Choix de la personne : B.**

**C. Mesures brutes récentes et agrégats par heure et par jour.** Statistiques les plus rapides et historique extensible, mais plus de code pour un besoin de deux mois.

## Conception

**Décidé par la personne**

- Seuls les changements d'état sont stockés, pour les composants, la box et les entités.
- Les statistiques portent sur deux mois et couvrent la disponibilité des composants, de la box, des entités, et les vitesses de la box.

**Mes choix, à corriger**

- **Lecture de la demande.** Je lis « composants Home Assistant » comme les composants surveillés : Home Assistant et les Tapo. La box a ses propres statistiques. L'agent n'a pas de statistique de disponibilité : il sert de trace de présence (voir plus bas).
- **Tables.**
  - `component_outages` et `entity_outages` : une ligne par coupure (début, fin ou vide si en cours, motif de fin), dans deux tables séparées pour avoir de vraies clés étrangères. `components` fixe la liste des composants et leurs libellés. Seules les coupures sont stockées : la disponibilité est le temps observé moins le temps de coupure.
  - `observation_periods` : les périodes pendant lesquelles l'agent a tourné (début, dernière présence), une seule ligne étant mise à jour chaque minute.
  - `speed_samples` : un échantillon par minute tant que la Freebox répond (trafic descendant et montant, débit de la ligne descendant et montant). Environ 94 000 lignes sur 65 jours.
  - `entities` : identifiant, nom, domaine, première et dernière apparition.
  - `current_status` : une ligne par composant, écrasée à chaque cycle, pour que `/status` continue de fonctionner sans la trace minute par minute.
  - `kv` : inchangée (état de l'alerte).
- **Composants.** Une coupure s'ouvre au premier contrôle raté et se ferme au premier contrôle réussi, ce qui coïncide avec le début de la série utilisée par l'alerte de 60 minutes. Pour les Tapo, le composant est en coupure dès qu'au moins un appareil est hors ligne ; le détail par appareil vient des entités.
- **Entités.** À chaque cycle, l'agent compare l'état lu de chaque entité à l'état connu. Une entité qui passe à « unavailable » ouvre une coupure, une entité qui en sort la ferme. « unknown » n'est pas une coupure. Une entité absente de la liste (supprimée) ferme sa coupure et n'est plus suivie. Une entité vue pour la première fois déjà indisponible ouvre une coupure à cet instant.
- **Quand Home Assistant ne répond pas.** Les entités ne sont pas lues et aucune coupure d'entité n'est ouverte. Pour les statistiques d'entités, le temps de coupure du composant Home Assistant est retiré du temps observé.
- **Arrêt et redémarrage de l'agent.** Au démarrage, si la dernière présence date de plus de 3 minutes, la période d'observation est fermée à la dernière présence, toutes les coupures encore ouvertes sont fermées à cet instant (la suite est inconnue), puis une nouvelle période s'ouvre. Sinon la période continue. La même règle s'applique pendant l'exécution (veille ou hibernation du PC, horloge reculée) ; voir le modèle de données.
- **Calcul.** Fait à la lecture, sur une fenêtre donnée : disponibilité = 1 − (temps de coupure ∩ temps observé) / temps observé. Une coupure en cours compte jusqu'à maintenant. Chaque résultat porte aussi la part de la fenêtre réellement observée, pour signaler des données partielles.
- **API en lecture seule, même jeton que le reste.** Paramètre `days` (entier >= 1, sinon 422 ; défaut 60, plafonné à la durée de conservation, valeur effective renvoyée) ; les jours sont découpés en heure de Paris, le stockage reste en UTC.
  - `GET /stats/components` : pour `freebox`, `home_assistant` et `tapo` (jamais `agent`), par composant, disponibilité, nombre de coupures, durée totale, plus longue coupure, série par jour.
  - `GET /stats/box` : disponibilité de la Freebox et, par jour, moyenne, minimum et maximum du trafic et du débit de ligne.
  - `GET /stats/entities` : entités triées de la moins à la plus disponible, avec disponibilité, nombre de coupures, plus longue coupure et état actuel ; paginée.
  - `GET /stats/entities/{entity_id}` : la liste des coupures (début, fin) et la série par jour.
- **Conservation.** `keep_days` passe de 60 à 65 jours, pour que deux mois complets soient toujours disponibles. La purge nocturne supprime les coupures terminées avant la limite, les échantillons de vitesse et les périodes d'observation plus anciens, et les entités sans coupure non vues depuis la limite. Une coupure qui chevauche la limite est gardée entière ; les calculs la tronquent à la fenêtre.
- **Migration.** Au premier démarrage de la nouvelle version, conversion unique des lignes de `checks` en coupures et en échantillons de vitesse ; les lignes du composant `agent` donnent les périodes d'observation (un trou de plus de 3 minutes est un arrêt). `checks` reste en place, n'est plus alimentée et sert de filet de sécurité.
- **Entités bruyantes.** Une liste d'exclusion dans la config (motifs comme `device_tracker.*`), vide par défaut ; les entités exclues ne sont ni suivies ni listées.

**Précision du 10 décembre.** Le modèle de données détaillé (tables, relations, schéma SQL, dictionnaire de données) est dans le document « Modèle de données : statistiques de disponibilité ». Il remplace la table unique `outages` par deux tables, `component_outages` et `entity_outages`, et ajoute la table `components` et la colonne `end_reason`. En cas de différence entre les deux documents, le modèle de données fait foi.

**Précisions de réalisation.** Écarts et choix constatés en construisant (détail dans la section « Écarts constatés à la réalisation » du plan et dans le modèle de données) : la v1 laissait `user_version` à 0 ; une entité n'est en coupure que dans l'état exact « unavailable » ; les horodatages écrits sont tronqués à la seconde (`…Z`) ; le calcul des statistiques suit les règles de fenêtre et de temps observé du modèle de données ; `/stats/entities` est limité à 1000 lignes par requête (500 par défaut) ; la dépendance `tzdata` est requise sous Windows pour le fuseau `Europe/Paris` ; les noms `bandwidth_down` et `bandwidth_up` du débit de ligne sont à confirmer sur la Freebox réelle.

## Limites connues

- Résolution d'une minute : une coupure plus courte peut passer inaperçue.
- Plus de trace brute minute par minute : on ne peut plus relire un contrôle précis, seulement son résumé.
- Si le PC est éteint, la période n'est pas observée : elle n'est ni disponible ni en panne.
- Une entité qui oscille beaucoup crée beaucoup de petites lignes.
- Au début, les statistiques ne couvrent que l'historique converti de la v1.

## Laissé au constructeur

- L'atomicité des écritures d'un cycle. Le schéma SQL est fixé par le modèle de données.
- Le calcul d'intersection d'intervalles et ses tests aux limites : coupure à cheval sur la fenêtre, coupure en cours, arrêt de l'agent, Home Assistant injoignable.
- La lecture du débit de ligne dans l'API de la Freebox.
- Le traitement des entités renommées ou supprimées, et la pagination.
- Une vérification des temps de réponse sur environ 65 jours de données simulées.
