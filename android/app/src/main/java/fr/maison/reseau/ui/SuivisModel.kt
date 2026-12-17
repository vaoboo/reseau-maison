package fr.maison.reseau.ui

import fr.maison.reseau.EntityGroup
import fr.maison.reseau.EntityRow
import fr.maison.reseau.groupRows
import fr.maison.reseau.isUnavailable

/** VAO-76 : compteurs de la ligne « Suivis » de l'Accueil (entités suivies, en ligne / hors ligne). */
data class SuivisCounts(val total: Int, val online: Int, val offline: Int)

fun suivisCounts(rows: List<EntityRow>, ids: Set<String>): SuivisCounts {
    val followed = rows.filter { it.entity.entityId in ids }
    val offline = followed.count(::isUnavailable)
    return SuivisCounts(followed.size, followed.size - offline, offline)
}

/** VAO-76 : groupes de l'écran Suivis (même regroupement par appareil que la liste Entités). */
fun suivisGroups(rows: List<EntityRow>, ids: Set<String>, devicesKnown: Boolean): List<EntityGroup> =
    groupRows(rows.filter { it.entity.entityId in ids }, devicesKnown)
