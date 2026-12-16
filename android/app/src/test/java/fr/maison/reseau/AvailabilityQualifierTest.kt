package fr.maison.reseau

import fr.maison.reseau.ui.AvailabilityQualifier
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.availabilityQualifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** VAO-25 : qualificatif de disponibilité, mêmes seuils que la couleur `pctColor`. */
class AvailabilityQualifierTest {
    @Test
    fun sameThresholdsAsTheColour() {
        assertEquals(AvailabilityQualifier.Reliable, availabilityQualifier(99.0))
        assertEquals(AvailabilityQualifier.Watch, availabilityQualifier(98.9))
        assertEquals(AvailabilityQualifier.Watch, availabilityQualifier(95.0))
        assertEquals(AvailabilityQualifier.Weak, availabilityQualifier(94.9))
        assertNull(availabilityQualifier(null))
    }

    @Test
    fun everyLevelHasItsQualifier() {
        assertEquals(Thresholds.Level.Good, Thresholds.level(99.4))
        assertEquals(AvailabilityQualifier.Reliable, availabilityQualifier(99.4))
        assertEquals(AvailabilityQualifier.Watch, availabilityQualifier(96.1))
        assertEquals(AvailabilityQualifier.Weak, availabilityQualifier(71.0))
        assertNull(availabilityQualifier(null))
    }
}
