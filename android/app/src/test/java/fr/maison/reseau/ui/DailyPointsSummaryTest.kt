package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DailyPointsSummaryTest {
    @Test fun meanAndMaxOfTheDrawnPoints() {
        val summary = dailyPointsSummary(listOf(10.0, 20.0, 30.0))
        assertEquals(20.0, summary!!.mean, 0.001)
        assertEquals(30.0, summary.max, 0.001)
    }

    @Test fun noPointNoSummary() {
        assertNull(dailyPointsSummary(emptyList()))
    }

    @Test fun onePointIsMeanAndMax() {
        val summary = dailyPointsSummary(listOf(42.0))!!
        assertEquals(42.0, summary.mean, 0.001)
        assertEquals(42.0, summary.max, 0.001)
    }
}
