package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class EntityRowTextTest {
    @Test fun withoutHomonymThereIsNoIdentifierLine() {
        val t = entityRowText(null, "Indisponible depuis 5 h 37")
        assertNull(t.idLine)
        assertEquals("Indisponible depuis 5 h 37", t.state)
    }

    @Test fun homonymIdentifierIsAloneOnItsLineAndNotInTheState() {
        val t = entityRowText("ipcam_garage_c211_pan_left", "Indisponible depuis 5 h 37")
        assertEquals("ipcam_garage_c211_pan_left", t.idLine)
        assertEquals("Indisponible depuis 5 h 37", t.state)
        assertFalse(t.state.contains("ipcam"))
    }

    @Test fun stateKeepsTwoLinesAtMostSoTheDurationIsNotCut() {
        assertEquals(2, ENTITY_STATE_MAX_LINES)
        assertEquals(ENTITY_STATE_MAX_LINES, entityRowText(null, "Allumée").stateMaxLines)
        assertEquals(ENTITY_STATE_MAX_LINES, entityRowText("light_salon", "Allumée").stateMaxLines)
    }
}
