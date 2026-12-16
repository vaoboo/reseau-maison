package fr.maison.reseau

import fr.maison.reseau.ui.Thresholds

/** Période par défaut, partagée par Statistiques, Entités et Détail (7/30/60 jours, VAO-26). */
const val DEFAULT_PERIOD = 60

/**
 * Plus grand choix de période proposé (7/30/60) qui tient à la fois dans [days] et dans ce que l'agent
 * garde ([keepDays]) : un agent qui ne garde que 30 jours fait redescendre 60 sur 30. Un [days] inconnu,
 * ou un [keepDays] plus court que tous les choix, retombe sur le plus petit choix (7 jours).
 */
fun clampPeriod(days: Int, keepDays: Int): Int {
    val max = minOf(days, keepDays)
    return Thresholds.PERIODS.lastOrNull { it <= max } ?: Thresholds.PERIODS.first()
}

/** Libellé de la période choisi : « 30 jours » (colonne des Entités, titres du Détail). */
fun periodLabel(days: Int): String = "$days jours"
