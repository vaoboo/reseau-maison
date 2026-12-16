package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-19 : total du lien « Voir les N entités avec coupure », non plafonné par la carte À surveiller. */
class StatsWatchTotalTest {
    private fun st(id: String, outages: Int, pct: Double? = 99.0) =
        EntityStats(entityId = id, availabilityPct = pct, outageCount = outages)

    @Test
    fun countsEveryEntityWithAtLeastOneOutage() {
        val stats = listOf(st("a", 2), st("b", 0), st("c", 1), st("d", 5))
        assertEquals(3, watchTotalCount(stats))
    }

    @Test
    fun isNotCappedLikeTheCard() {
        val stats = (1..12).map { st("e.$it", 1) }
        assertEquals(12, watchTotalCount(stats))
        assertEquals(5, watchList(stats).size)
    }

    @Test
    fun emptyWithoutStats() {
        assertEquals(0, watchTotalCount(emptyList()))
    }
}
