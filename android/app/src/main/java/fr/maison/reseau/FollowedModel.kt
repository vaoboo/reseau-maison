package fr.maison.reseau

/**
 * VAO-76 : état de la sélection de suivi de CET appareil. [ids] null : pas encore chargée.
 * [pending] : sélection voulue quand l'enregistrement a échoué (rejouée par « Réessayer »).
 */
data class FollowedUi(
    val ids: Set<String>? = null,
    val saving: Boolean = false,
    val failed: Boolean = false,
    val pending: Set<String>? = null,
)

fun isFollowed(ui: FollowedUi, entityId: String): Boolean = ui.ids?.contains(entityId) == true

fun toggled(ids: Set<String>, entityId: String): Set<String> =
    if (entityId in ids) ids - entityId else ids + entityId
