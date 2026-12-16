package fr.maison.reseau.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object Thresholds {
    const val GOOD = 99.0   // disponibilité verte à partir de 99 %
    const val WARN = 95.0   // orange entre 95 % et 99 %, rouge en dessous
    val PERIODS = listOf(7, 30, 60)  // jours proposés dans le sélecteur
    const val DEFAULT_PERIOD = 60
    const val HOME_BOX_DAYS = 30     // KPI « disponibilité de la box »
    const val HOME_SPEED_DAYS = 7    // KPI « débit moyen descendant »
    const val ENTITIES_LIMIT = 500

    enum class Level { Good, Warn, Bad, Unknown }

    fun level(pct: Double?): Level = when {
        pct == null -> Level.Unknown
        pct >= GOOD -> Level.Good
        pct >= WARN -> Level.Warn
        else -> Level.Bad
    }
}

/** Colour of an availability figure: normal from 99,0 %, `warning` from 95,0 %, `error` below (Statistiques, Entités, « À surveiller »). */
@Composable
fun pctColor(pct: Double?): Color = pctInk(pct).color(LocalAppColors.current)

/** Qualificatif court de la disponibilité, mêmes seuils que [pctColor] (VAO-25). */
enum class AvailabilityQualifier { Reliable, Watch, Weak }

fun availabilityQualifier(pct: Double?): AvailabilityQualifier? = when (Thresholds.level(pct)) {
    Thresholds.Level.Good -> AvailabilityQualifier.Reliable
    Thresholds.Level.Warn -> AvailabilityQualifier.Watch
    Thresholds.Level.Bad -> AvailabilityQualifier.Weak
    Thresholds.Level.Unknown -> null
}
