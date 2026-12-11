package fr.maison.reseau.ui

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Width classes of the window (V3.3, tablet). Compact is the phone (Galaxy S25) and keeps the V3.2 rendering;
 * Medium is the tablet in portrait (rail and centered content only); Expanded is the tablet in landscape.
 */
enum class AppLayout { Compact, Medium, Expanded }

/** Material 3 width classes: Compact < 600 dp, Medium 600 to 839 dp, Expanded >= 840 dp. */
fun layoutFor(widthDp: Int): AppLayout = when {
    widthDp >= 840 -> AppLayout.Expanded
    widthDp >= 600 -> AppLayout.Medium
    else -> AppLayout.Compact
}

/** Provided by MainNav from the window width; Compact by default (previews, tests). */
val LocalAppLayout = staticCompositionLocalOf { AppLayout.Compact }

/**
 * Maximum width of [screen], centered in the window; null: the whole width. [detailFrom] tells a Detail opened
 * from Entities (two panes in Expanded) from one opened from Statistics.
 */
fun contentMaxWidthDp(layout: AppLayout, screen: Screen, detailFrom: Screen): Int? = when (layout) {
    AppLayout.Compact -> null
    AppLayout.Medium -> if (screen == Screen.Settings) 600 else 840
    AppLayout.Expanded -> when (screen) {
        Screen.Home, Screen.Stats -> 1200
        Screen.Settings -> 600
        Screen.Entities -> null
        Screen.Detail -> if (detailFrom == Screen.Entities) null else 840
    }
}
