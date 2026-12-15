# Application Android « Réseau maison »

Application en lecture seule : affiche l'état des composants du réseau maison
(fourni par l'agent Python, voir `../agent/README.md`), les statistiques de
disponibilité et la liste des entités Home Assistant. Version 2.0 (`versionCode 2`).

## Fonctions (v2)

- Accueil : pastille « VPN actif », état des composants (Freebox, Home Assistant,
  Appareils Tapo, Agent sur le PC) et indicateurs (disponibilité de la box sur 30 jours,
  débit moyen sur 7 jours).
- Statistiques : disponibilité et débits sur 7, 30 ou 60 jours, avec bandes journalières.
- Entités : liste avec recherche et filtres, disponibilité par entité, fenêtre de détail
  (pannes, historique journalier).
- Sans VPN ou agent injoignable : bandeau gris et dernières valeurs connues. Avec un agent
  v1 (404 sur `/stats`) : « statistiques indisponibles », le reste fonctionne.
- Seuils de couleur (99 % / 95 %) et périodes : `ui/Thresholds.kt`.

## Prérequis

- JDK 17 (`JAVA_HOME` défini).
- Android SDK (plateforme 36, build-tools 36.0.0). Son chemin se déclare dans
  `android/local.properties` (fichier ignoré par git) :
  `sdk.dir=C\:\\Users\\<utilisateur>\\AppData\\Local\\Android\\Sdk`

## Construire

```
cd android
./gradlew testDebugUnitTest assembleDebug
```

Dans PowerShell ou cmd, utiliser `gradlew.bat` à la place de `./gradlew`.

L'APK (signé avec la clé de debug, suffisant pour un usage personnel) est produit ici :
`app/build/outputs/apk/debug/app-debug.apk`. Il n'est pas versionné.

## Installer

- Avec adb (téléphone en mode débogage USB) :
  `adb install -r app/build/outputs/apk/debug/app-debug.apk`
- Ou copier le fichier sur le téléphone et l'ouvrir ; autoriser au préalable
  l'installation depuis des « sources inconnues » pour l'application utilisée.

## Premier lancement

Ouvrir les réglages de l'application et renseigner :

- « Adresse de l'agent » : `http://<ip-du-pc>:<port>` (adresse du PC qui exécute l'agent,
  la même que `bind_host` dans la config de l'agent ; le schéma `http://` est obligatoire) ;
- « Jeton » : la valeur `api_token` de `agent/config.toml`.

Le jeton circule en HTTP simple, uniquement à l'intérieur du réseau local ou du
VPN (le trafic en clair est donc autorisé dans l'application pour cette raison).

## Notifications (ntfy)

Installer l'application ntfy sur le téléphone et s'abonner au canal
`ntfy_topic` de la config de l'agent (serveur par défaut : `https://ntfy.sh`,
ou la valeur de `ntfy_server`).

## Essai de bout en bout (manuel)

Ces étapes nécessitent le téléphone, le VPN et le vrai Home Assistant.

1. Hors du wifi maison, VPN actif : l'accueil montre les composants et les indicateurs ;
   les onglets Statistiques (7, 30, 60 jours) et Entités (recherche, filtres, détail) fonctionnent.
2. VPN coupé : le bandeau « VPN coupé ou agent injoignable » apparaît.
3. Essai de l'alerte :
   - mettre `alert_after_minutes = 2` dans `agent/config.toml` et redémarrer le service (`nssm restart ReseauAgent`) ;
   - invalider temporairement le jeton Home Assistant de l'agent ;
   - attendre environ 5 minutes : une notification « hors ligne » arrive via ntfy ;
   - rétablir le jeton : exactement une notification « de nouveau en ligne » arrive ;
   - remettre `alert_after_minutes = 60` et redémarrer le service (`nssm restart ReseauAgent`).

## Revue UI/UX

Un sous-agent Claude Code, `arc-ui` (ARC_UI) (`.claude/agents/arc-ui.md`), relit l'application et propose des améliorations, en lecture seule.

1. Déposer une ou plusieurs captures dans `doc/captures/` (nommage dans son README).
2. Dans une session Claude Code ouverte dans le dépôt, demander « lance la revue UI » ou `@agent-arc-ui`, avec un sujet éventuel (« seulement l'écran des entités »).
3. Lire le rapport dans `doc/revues/`.

L'agent utilise le modèle le plus capable et consulte des pages web : une revue consomme beaucoup de tokens.
