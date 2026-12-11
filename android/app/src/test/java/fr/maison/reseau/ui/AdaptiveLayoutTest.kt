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
    }

    @Test fun expandedWidths() {
        assertEquals(1200, contentMaxWidthDp(AppLayout.Expanded, Screen.Home, Screen.Entities))
        assertEquals(1200, contentMaxWidthDp(AppLayout.Expanded, Screen.Stats, Screen.Entities))
        assertEquals(840, contentMaxWidthDp(AppLayout.Expanded, Screen.Detail, Screen.Stats))
        assertEquals(600, contentMaxWidthDp(AppLayout.Expanded, Screen.Settings, Screen.Home))
        // List and detail side by side use the whole width.
        assertNull(contentMaxWidthDp(AppLayout.Expanded, Screen.Entities, Screen.Entities))
        assertNull(contentMaxWidthDp(AppLayout.Expanded, Screen.Detail, Screen.Entities))
    }
}
