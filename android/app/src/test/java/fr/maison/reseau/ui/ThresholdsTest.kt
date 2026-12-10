package fr.maison.reseau.ui

import fr.maison.reseau.ui.Thresholds.Level
import org.junit.Assert.assertEquals
import org.junit.Test

class ThresholdsTest {
    @Test
    fun levels() {
        assertEquals(Level.Good, Thresholds.level(99.8))
        assertEquals(Level.Good, Thresholds.level(99.0))
        assertEquals(Level.Warn, Thresholds.level(98.9))
        assertEquals(Level.Warn, Thresholds.level(95.0))
        assertEquals(Level.Bad, Thresholds.level(94.2))
        assertEquals(Level.Unknown, Thresholds.level(null))
    }

    @Test
    fun periods() {
        assertEquals(listOf(7, 30, 60), Thresholds.PERIODS)
    }
}
