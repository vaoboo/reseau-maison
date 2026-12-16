package fr.maison.reseau.ui

/**
 * VAO-63 : action ouverte par une rangée d'infrastructure de l'Accueil.
 * Freebox et Agent (PC) ouvrent Statistiques ; Home Assistant ouvre Entités ;
 * Appareils Tapo ouvre son panneau. Sans données (`/status` absent, rangées
 * placeholders), Agent et Tapo n'ouvrent rien : comportement actuel conservé.
 * Freebox et Home Assistant gardent leur action même sans données (inchangé).
 */
enum class HomeInfraAction { Stats, Entities, TapoPanel, None }

fun homeInfraAction(componentId: String, hasStatus: Boolean): HomeInfraAction = when (componentId) {
    "freebox" -> HomeInfraAction.Stats
    "agent" -> if (hasStatus) HomeInfraAction.Stats else HomeInfraAction.None
    "home_assistant" -> HomeInfraAction.Entities
    "tapo" -> if (hasStatus) HomeInfraAction.TapoPanel else HomeInfraAction.None
    else -> HomeInfraAction.None
}
