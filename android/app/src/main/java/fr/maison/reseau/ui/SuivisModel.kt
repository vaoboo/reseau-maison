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

/**
 * VAO-76 : identifiants de composants couverts par la sélection de CET appareil :
 * `ha:<device_id>` pour chaque appareil d'une entité suivie, et `meross:<entity_id>`
 * pour chaque entité suivie (l'id du composant Meross est son entité principale ;
 * les clés meross sans composant correspondant sont sans effet).
 */
fun followedComponentIds(rows: List<EntityRow>, ids: Set<String>): Set<String> = buildSet {
    rows.filter { it.entity.entityId in ids }.mapNotNull { it.entity.deviceId }.forEach { add("ha:$it") }
    ids.forEach { add("meross:$it") }
}
