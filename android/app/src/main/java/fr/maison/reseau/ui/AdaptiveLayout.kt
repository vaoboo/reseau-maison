package fr.maison.reseau.ui

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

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
        Screen.Devices, Screen.Followed -> 840
        // VAO-90 : la liste Réseau et son détail vivent côte à côte, comme Entités.
        Screen.Network -> null
    }
}

/** Navigation rail on the left outside Compact; the phone keeps its bottom bar. */
fun usesRail(layout: AppLayout): Boolean = layout != AppLayout.Compact

/** Default width of the navigation rail (V3.3). */
const val NAV_RAIL_WIDTH_DP = 80

/**
 * Width of the navigation rail (VAO-106, R1/R4): 80 dp at normal font, 96 dp above font scale 1.15 so
 * « Statistiques » fits on one line instead of being cut even at the minimum 10 sp. At 1.0 nothing changes.
 */
fun railWidthDp(fontScale: Float): Int = if (fontScale > 1.15f) 96 else NAV_RAIL_WIDTH_DP

/**
 * Tab highlighted in the bottom bar or the rail; null: no navigation shown (Settings, full-screen Detail).
 * In Expanded, the Detail opened from Entities is the right pane of the Entities tab.
 */
fun navTab(layout: AppLayout, screen: Screen, detailFrom: Screen): Screen? = when (screen) {
    Screen.Home, Screen.Stats, Screen.Entities -> screen
    Screen.Detail -> if (isListDetail(layout, screen, detailFrom)) Screen.Entities else null
    Screen.Settings, Screen.Devices, Screen.Network, Screen.Followed -> null
}

/**
 * V3.3: list and detail side by side. The navigation state is the V3.2 one: an entity opened from Entities is
 * [Screen.Detail] with [detailFrom] = [Screen.Entities]; in Expanded it is drawn as two panes. Back keeps the V3.2
 * [back]: from the detail to Entities (the selection is cleared), then to Home.
 */
fun isListDetail(layout: AppLayout, screen: Screen, detailFrom: Screen): Boolean =
    layout == AppLayout.Expanded && screen == Screen.Detail && detailFrom == Screen.Entities

/** Entity highlighted in the list pane: the one shown on the right, only while the two panes show it. */
fun paneSelection(layout: AppLayout, screen: Screen, detailFrom: Screen, selectedId: String?): String? =
    if (isListDetail(layout, screen, detailFrom)) selectedId else null

/** Width of the list pane beside the detail (Expanded): 420 dp since V3.4 (VAO-8), 380 dp in V3.3. */
const val LIST_PANE_WIDTH_DP = 420

/**
 * Maximum width of the bottom panels (days, Tapo, Freebox offer): not stretched over the tablet in landscape.
 * Same value as Material's default, stated on purpose; no effect under 640 dp (the phone).
 */
val SHEET_MAX_WIDTH = 640.dp
