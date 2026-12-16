package fr.maison.reseau.ui

import fr.maison.reseau.BoxStats
import fr.maison.reseau.ComponentsStats
import fr.maison.reseau.StatsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** VAO-22 : la légende d'état sous les KPI ne s'affiche que quand les statistiques manquent. */
class KpiStateTest {
    private fun data() = StatsUiState.Data(
        period = 30,
        components = ComponentsStats(generatedAt = "2026-12-16T10:00:00+00:00", days = 30),
        box = BoxStats(days = 30),
    )

    @Test
    fun dataHasNoCaption() {
        assertNull(kpiCaption(data()))
    }

    @Test
    fun unavailableExplainsTheDash() {
        assertEquals(KpiCaption.Unavailable, kpiCaption(StatsUiState.Unavailable))
    }

    @Test
    fun loadingSaysItIsWaiting() {
        assertEquals(KpiCaption.Waiting, kpiCaption(StatsUiState.Loading))
    }

    @Test
    fun unreachableAlsoExplainsTheDash() {
        assertEquals(KpiCaption.Unavailable, kpiCaption(StatsUiState.Unreachable(lastKnown = null)))
    }

    @Test
    fun unauthorizedAlsoExplainsTheDash() {
        assertEquals(KpiCaption.Unavailable, kpiCaption(StatsUiState.Unauthorized))
    }
}
