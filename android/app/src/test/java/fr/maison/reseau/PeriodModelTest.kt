package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-26 : une seule période (7/30/60 jours) pour Statistiques, Entités et Détail. */
class PeriodModelTest {
    @Test
    fun defaultIsSixty() {
        assertEquals(60, DEFAULT_PERIOD)
    }

    @Test
    fun periodIsClampedToWhatTheAgentKeepsAndToTheKnownChoices() {
        assertEquals(7, clampPeriod(1, keepDays = 60))
        assertEquals(30, clampPeriod(30, keepDays = 60))
        assertEquals(60, clampPeriod(60, keepDays = 65))
        // L'agent ne garde que 30 jours : 60 redescend sur le plus grand choix autorisé.
        assertEquals(30, clampPeriod(60, keepDays = 30))
    }

    @Test
    fun aKeepShorterThanEveryChoiceFallsBackToTheSmallestChoice() {
        assertEquals(7, clampPeriod(30, keepDays = 3))
    }

    @Test
    fun labelFollowsTheChosenPeriod() {
        assertEquals("30 jours", periodLabel(30))
        assertEquals("7 jours", periodLabel(7))
    }
}
