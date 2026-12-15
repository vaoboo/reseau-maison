package fr.maison.reseau.ui

import androidx.compose.ui.graphics.Color

/** Opacity of the speed curve (line, area, isolated point) when the statistics are stale. Never applied to a text. */
const val STALE_CURVE_ALPHA = 0.5f

/** Look of a Statistics card: [showStalePill] (« périmé » after the title) and [curveAlpha] (speed curve only). */
data class StaleCardLook(val showStalePill: Boolean, val curveAlpha: Float)

fun staleCardLook(stale: Boolean): StaleCardLook =
    if (stale) StaleCardLook(showStalePill = true, curveAlpha = STALE_CURVE_ALPHA)
    else StaleCardLook(showStalePill = false, curveAlpha = 1f)

/** Text and background of the « périmé » pill: neutral tokens (about 8 to 1 in light, 7 to 1 in dark). */
fun stalePillColors(c: AppColors): Pair<Color, Color> = c.onSurfaceVariant to c.neutralChip
