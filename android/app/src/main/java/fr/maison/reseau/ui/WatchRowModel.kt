package fr.maison.reseau.ui

import fr.maison.reseau.EntityStats

/**
 * VAO-65 (revue G5) : ligne de la carte « À surveiller » de Statistiques.
 * Le nom affiché est celui de l'écran aujourd'hui (nom d'affichage, sinon
 * identifiant). Un nom d'un seul mot tient sur une ligne avec points de
 * suspension au milieu (R1, comme l'identifiant d'homonyme dans Entités,
 * VAO-8) : jamais coupé en pleine chaîne sur deux lignes ; le nom complet
 * reste visible dans le Détail. Un nom en plusieurs mots garde ses deux
 * lignes au plus, césure aux espaces. La note de coupures ([outageNote])
 * est liée par des espaces insécables dans chaque syntagme : « la plus »
 * d'un tenant, et « longue : … » avec la durée (jamais tronquée à police
 * 1,3 sur S25, vérifié sur capture). Le retour à la ligne casse donc avant
 * « la plus longue », ou entre « plus » et « longue » quand la place manque,
 * mais jamais avant la durée seule (R2).
 */
data class WatchRowModel(
    val title: String,
    val titleMaxLines: Int,
    val titleMiddleEllipsis: Boolean,
    val subtitle: String,
    val subtitleMaxLines: Int,
)

fun watchRowModel(entity: EntityStats): WatchRowModel {
    val title = entity.friendlyName ?: entity.entityId
    val singleWord = !title.contains(' ') && !title.contains('\u00A0')
    return WatchRowModel(
        title = title,
        titleMaxLines = if (singleWord) 1 else 2,
        titleMiddleEllipsis = singleWord,
        subtitle = outageNote(entity.outageCount, entity.longestOutageS)
            .split(" · ")
            .joinToString(" · ") { it.bondedSegment() },
        subtitleMaxLines = 2,
    )
}

/**
 * Lie les mots d'un segment. Pour « la plus longue : 2 h » : « la plus » reste
 * lié, et « longue : 2 h » aussi (durée comprise) ; seule la césure entre
 * « plus » et « longue » subsiste, pour ne jamais tronquer la durée quand le
 * segment entier ne tient pas sur une ligne (police 1,3, S25).
 */
private fun String.bondedSegment(): String {
    val parts = split(" : ", limit = 2)
    if (parts.size == 1) return replace(' ', '\u00A0')
    val words = parts[0].split(' ')
    val label = if (words.size > 1) "${words.dropLast(1).joinToString("\u00A0")} ${words.last()}" else parts[0]
    return "$label\u00A0:\u00A0${parts[1].replace(' ', '\u00A0')}"
}
