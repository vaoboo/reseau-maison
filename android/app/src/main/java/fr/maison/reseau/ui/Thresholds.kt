package fr.maison.reseau.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import fr.maison.reseau.R
import java.util.Locale

object Thresholds {
    const val GOOD = 99.0   // disponibilité verte à partir de 99 %
    const val WARN = 95.0   // orange entre 95 % et 99 %, rouge en dessous
    val PERIODS = listOf(7, 30, 60)  // jours proposés dans le sélecteur
    const val DEFAULT_PERIOD = fr.maison.reseau.DEFAULT_PERIOD  // 60, défini avec la période partagée (VAO-26)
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

/** Libellé du qualificatif (« fiable », « à surveiller », « faible »), nul quand le pourcentage est inconnu (VAO-25). */
@Composable
fun availabilityQualifierLabel(pct: Double?): String? = when (availabilityQualifier(pct)) {
    AvailabilityQualifier.Reliable -> stringResource(R.string.entities_pct_reliable)
    AvailabilityQualifier.Watch -> stringResource(R.string.entities_pct_watch)
    AvailabilityQualifier.Weak -> stringResource(R.string.entities_pct_weak)
    null -> null
}

/** « 99,4 % · fiable », ou le pourcentage seul quand il n'a pas de qualificatif (VAO-25). */
@Composable
fun availabilityText(pct: Double?): String {
    val label = availabilityQualifierLabel(pct)
    val value = formatPct(pct)
    return if (label == null) value else "$value · $label"
}

/** Annonce TalkBack « disponibilité 99,4 pour cent, fiable », nulle quand le pourcentage est inconnu (VAO-25). */
@Composable
fun availabilityDescription(pct: Double?): String? {
    if (pct == null) return null
    val label = availabilityQualifierLabel(pct) ?: return null
    return stringResource(R.string.entities_pct_a11y, String.format(Locale.FRANCE, "%.1f", pct), label)
}
