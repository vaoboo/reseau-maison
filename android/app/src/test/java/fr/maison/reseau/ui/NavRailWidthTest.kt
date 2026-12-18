package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * VAO-106 (UX-02, R1/R4): at font scale 1.3 « Statistiques » is cut in the rail even at the minimum 10 sp,
 * so the rail widens from 80 dp to 96 dp above 1.15. At 1.0 the rendering is strictly unchanged.
 */
class NavRailWidthTest {
    @Test fun normalFontKeepsTheDefaultRailWidth() {
        assertEquals(80, railWidthDp(1.0f))
        assertEquals(80, railWidthDp(0.85f))
    }

    @Test fun thresholdIsExclusive() {
        assertEquals(80, railWidthDp(1.15f))
        assertEquals(96, railWidthDp(1.16f))
    }

    @Test fun largeFontWidensTheRail() {
        assertEquals(96, railWidthDp(1.3f))
        assertEquals(96, railWidthDp(1.5f))
        assertEquals(96, railWidthDp(2.0f))
    }
}
