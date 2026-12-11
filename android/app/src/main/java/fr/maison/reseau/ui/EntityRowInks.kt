package fr.maison.reseau.ui

import androidx.compose.ui.graphics.Color

/** Text colour roles of a row, translated into theme tokens by [color] (no colour written in a screen). */
enum class Ink { OnSurface, OnSurfaceVariant, OnPrimaryContainer, OnErrorContainer, Warning, Error }

fun Ink.color(c: AppColors): Color = when (this) {
    Ink.OnSurface -> c.onSurface
    Ink.OnSurfaceVariant -> c.onSurfaceVariant
    Ink.OnPrimaryContainer -> c.onPrimaryContainer
    Ink.OnErrorContainer -> c.onErrorContainer
    Ink.Warning -> c.warning
    Ink.Error -> c.error
}

/** Colour of an availability figure: normal from 99,0 %, `warning` from 95,0 %, `error` below. */
fun pctInk(pct: Double?): Ink = when (Thresholds.level(pct)) {
    Thresholds.Level.Warn -> Ink.Warning
    Thresholds.Level.Bad -> Ink.Error
    else -> Ink.OnSurface
}

/**
 * Colours of an entity row: [title] (name), [state] (state line and homonym identifier), [pct] (availability),
 * [period] (« 60 jours »), and [badgeRing] (2 dp `surface` ring around the icon badge).
 */
data class EntityRowInks(val title: Ink, val state: Ink, val pct: Ink, val period: Ink, val badgeRing: Boolean)

/**
 * V3.4 (VAO-10): the selected row (tablet, list and detail side by side) has a `primaryContainer` background; all
 * its texts use the matching `onPrimaryContainer` (contrast at least 4,5 to 1 in both themes) and its badge gets a
 * ring so that it stands out from the background. The unavailable state stays visible through the state text and
 * the red badge. Other rows keep the V3.3 colours.
 */
fun entityRowInks(selected: Boolean, down: Boolean, pct: Double?): EntityRowInks =
    if (selected) {
        EntityRowInks(Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, badgeRing = true)
    } else {
        EntityRowInks(
            title = Ink.OnSurface,
            state = if (down) Ink.OnErrorContainer else Ink.OnSurfaceVariant,
            pct = pctInk(pct),
            period = Ink.OnSurfaceVariant,
            badgeRing = false,
        )
    }
