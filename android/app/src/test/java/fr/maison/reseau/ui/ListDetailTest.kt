package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListDetailTest {
    @Test fun twoPanesOnlyInExpandedForADetailOpenedFromEntities() {
        assertTrue(isListDetail(AppLayout.Expanded, Screen.Detail, Screen.Entities))
        assertFalse(isListDetail(AppLayout.Expanded, Screen.Detail, Screen.Stats))
        assertFalse(isListDetail(AppLayout.Expanded, Screen.Entities, Screen.Entities))
        assertFalse(isListDetail(AppLayout.Medium, Screen.Detail, Screen.Entities))
        assertFalse(isListDetail(AppLayout.Compact, Screen.Detail, Screen.Entities))
    }

    @Test fun selectionShownOnlyInTwoPanes() {
        assertEquals("light.salon", paneSelection(AppLayout.Expanded, Screen.Detail, Screen.Entities, "light.salon"))
        assertNull(paneSelection(AppLayout.Expanded, Screen.Entities, Screen.Entities, "light.salon"))
        assertNull(paneSelection(AppLayout.Compact, Screen.Detail, Screen.Entities, "light.salon"))
        assertNull(paneSelection(AppLayout.Expanded, Screen.Detail, Screen.Stats, "light.salon"))
    }

    @Test fun backClearsTheSelectionFirstThenGoesHome() {
        // Expanded with an entity chosen: Back leaves the list without selection.
        val first = back(Screen.Detail, settingsFrom = Screen.Home, detailFrom = Screen.Entities)
        assertEquals(Screen.Entities, first)
        assertNull(paneSelection(AppLayout.Expanded, first!!, Screen.Entities, "light.salon"))
        // Without selection, Back behaves as in V3.2.
        assertEquals(Screen.Home, back(Screen.Entities, settingsFrom = Screen.Home, detailFrom = Screen.Entities))
    }

    @Test fun detailFromStatsStaysFullScreenAndGoesBackToStats() {
        assertFalse(isListDetail(AppLayout.Expanded, Screen.Detail, Screen.Stats))
        assertEquals(840, contentMaxWidthDp(AppLayout.Expanded, Screen.Detail, Screen.Stats))
        assertEquals(Screen.Stats, back(Screen.Detail, settingsFrom = Screen.Home, detailFrom = Screen.Stats))
    }

    @Test fun listPaneIs420DpAndTheTabletDetailKeepsAtLeast600Dp() {
        // V3.4 (VAO-8): Galaxy Tab S6 Lite in landscape, about 1 333 dp wide, rail of 80 dp.
        assertEquals(420, LIST_PANE_WIDTH_DP)
        assertTrue(1333 - 80 - LIST_PANE_WIDTH_DP >= 600)
    }
}
