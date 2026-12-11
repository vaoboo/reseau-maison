package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DayStripA11yTest {
    @Test fun counts_available_down_and_unmeasured_days() =
        assertEquals("60 jours : 57 disponibles, 2 avec coupure, 1 sans mesure", dayStripDescription(60, setOf(3, 4), setOf(0)))

    @Test fun all_available() = assertEquals("7 jours : 7 disponibles", dayStripDescription(7, emptySet(), emptySet()))

    @Test fun a_day_both_down_and_unknown_counts_as_down() =
        assertEquals("7 jours : 6 disponibles, 1 avec coupure", dayStripDescription(7, setOf(2), setOf(2)))
}
