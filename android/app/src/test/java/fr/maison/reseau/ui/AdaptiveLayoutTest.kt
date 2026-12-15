package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AdaptiveLayoutTest {
    @Test fun widthClasses() {
        assertEquals(AppLayout.Compact, layoutFor(411))
        assertEquals(AppLayout.Compact, layoutFor(599))
        assertEquals(AppLayout.Medium, layoutFor(600))
        assertEquals(AppLayout.Medium, layoutFor(839))
        assertEquals(AppLayout.Expanded, layoutFor(840))
        assertEquals(AppLayout.Expanded, layoutFor(1333))
    }

    @Test fun compactKeepsFullWidthEverywhere() {
        Screen.entries.forEach {
            assertNull(contentMaxWidthDp(AppLayout.Compact, it, Screen.Entities))
            assertNull(contentMaxWidthDp(AppLayout.Compact, it, Screen.Stats))
        }
    }

    @Test fun mediumCentersContent() {
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Home, Screen.Entities))
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Stats, Screen.Entities))
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Entities, Screen.Entities))
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Detail, Screen.Entities))
        assertEquals(600, contentMaxWidthDp(AppLayout.Medium, Screen.Settings, Screen.Home))
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Devices, Screen.Home))
        assertEquals(840, contentMaxWidthDp(AppLayout.Medium, Screen.Network, Screen.Home))
    }

    @Test fun expandedWidths() {
        assertEquals(1200, contentMaxWidthDp(AppLayout.Expanded, Screen.Home, Screen.Entities))
        assertEquals(1200, contentMaxWidthDp(AppLayout.Expanded, Screen.Stats, Screen.Entities))
        assertEquals(840, contentMaxWidthDp(AppLayout.Expanded, Screen.Detail, Screen.Stats))
        assertEquals(600, contentMaxWidthDp(AppLayout.Expanded, Screen.Settings, Screen.Home))
        assertEquals(840, contentMaxWidthDp(AppLayout.Expanded, Screen.Devices, Screen.Home))
        assertEquals(840, contentMaxWidthDp(AppLayout.Expanded, Screen.Network, Screen.Home))
        // List and detail side by side use the whole width.
        assertNull(contentMaxWidthDp(AppLayout.Expanded, Screen.Entities, Screen.Entities))
        assertNull(contentMaxWidthDp(AppLayout.Expanded, Screen.Detail, Screen.Entities))
    }

    @Test fun railOutsideCompact() {
        assertEquals(false, usesRail(AppLayout.Compact))
        assertEquals(true, usesRail(AppLayout.Medium))
        assertEquals(true, usesRail(AppLayout.Expanded))
    }

    @Test fun navTabHighlightsTheActiveTab() {
        AppLayout.entries.forEach { l ->
            assertEquals(Screen.Home, navTab(l, Screen.Home, Screen.Entities))
            assertEquals(Screen.Stats, navTab(l, Screen.Stats, Screen.Entities))
            assertEquals(Screen.Entities, navTab(l, Screen.Entities, Screen.Entities))
            assertNull(navTab(l, Screen.Settings, Screen.Entities))
            assertNull(navTab(l, Screen.Detail, Screen.Stats))
            assertNull(navTab(l, Screen.Devices, Screen.Entities))
            assertNull(navTab(l, Screen.Network, Screen.Entities))
        }
        // The Detail opened from Entities is the right pane of the Entities tab in Expanded only.
        assertEquals(Screen.Entities, navTab(AppLayout.Expanded, Screen.Detail, Screen.Entities))
        assertNull(navTab(AppLayout.Medium, Screen.Detail, Screen.Entities))
        assertNull(navTab(AppLayout.Compact, Screen.Detail, Screen.Entities))
    }
}
