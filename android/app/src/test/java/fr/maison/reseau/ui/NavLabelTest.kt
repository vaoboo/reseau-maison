package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** V3.4, rule R4 (large fonts): navigation labels shrink by themselves from 12 sp down to 10 sp at the smallest. */
class NavLabelTest {
    @Test fun labelStartsAtTwelveSp() = assertEquals(12, NAV_LABEL_MAX_SP)

    @Test fun labelNeverGoesBelowTenSp() = assertEquals(10, NAV_LABEL_MIN_SP)

    @Test fun stepReachesTheMinimumFromTheMaximum() {
        assertTrue(NAV_LABEL_STEP_SP > 0)
        assertEquals(0, (NAV_LABEL_MAX_SP - NAV_LABEL_MIN_SP) % NAV_LABEL_STEP_SP)
    }
}
