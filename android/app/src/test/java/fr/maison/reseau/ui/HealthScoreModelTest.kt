package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthScoreModelTest {
    private val now = Instant.parse("2026-12-18T13:02:10Z")
    private fun c(id: String, ok: Boolean = true, at: String = "2026-12-18T13:02:00+00:00", metrics: Map<String, Double> = emptyMap()) =
        ComponentStatus(id, id, ok, null, metrics, at)
    private fun status(l: List<ComponentStatus>) = StatusResponse("2026-12-18T13:02:00+00:00", l)
    private val allOk = status(listOf(c("freebox"), c("home_assistant"), c("agent")))

    @Test fun allGood_is100Bon_noPenalty() {
        val s = computeHealthScore(downCountedComponents = 0, unavailableEntities = 0, boxAvailability30 = 100.0, tapoOffline = 0)
        assertEquals(100, s!!.score); assertEquals(HealthBand.Bon, s.band)
        assertTrue(s.contributions.all { it.points == 0 && !it.unknown })
    }
    @Test fun maquetteExample_87() {
        // 85? maquette: -6 entities(3) -5 box -2 tapo = 87
        val s = computeHealthScore(0, 3, 99.8, 2)!!
        assertEquals(87, s.score); assertEquals(HealthBand.Correct, s.band)
        assertEquals(listOf(-6,-5,-2), s.contributions.filter{it.points!=0}.map{it.points})
    }
    @Test fun countedComponentDown_minus30Each() {
        assertEquals(70, computeHealthScore(1,0,100.0,0)!!.score)
        assertEquals(HealthBand.Correct, computeHealthScore(1,0,100.0,0)!!.band)
        assertEquals(40, computeHealthScore(2,0,100.0,0)!!.score)
        assertEquals(HealthBand.Degrade, computeHealthScore(2,0,null,null)!!.band)
    }
    @Test fun caps_entities20_tapo10() {
        assertEquals(80, computeHealthScore(0,50,100.0,0)!!.score)
        assertEquals(90, computeHealthScore(0,0,100.0,50)!!.score)
        assertEquals(70, computeHealthScore(0,50,100.0,50)!!.score)
    }
    @Test fun box30_thresholds() {
        assertEquals(100, computeHealthScore(0,0,99.9,0)!!.score)
        assertEquals(95, computeHealthScore(0,0,99.89,0)!!.score)
        assertEquals(95, computeHealthScore(0,0,99.0,0)!!.score)
        assertEquals(90, computeHealthScore(0,0,98.99,0)!!.score)
    }
    @Test fun unknownFactors_noPoints_butListed() {
        val s = computeHealthScore(0, null, null, null)!!
        assertEquals(100, s.score)
        assertTrue(s.contributions.filter{it.unknown}.size>=3)
        assertTrue(s.contributions.all{it.points==0})
    }
    @Test fun bands_boundaries() {
        assertEquals(HealthBand.Bon, healthBand(90)); assertEquals(HealthBand.Correct, healthBand(89))
        assertEquals(HealthBand.Correct, healthBand(70)); assertEquals(HealthBand.Degrade, healthBand(69))
        assertEquals(HealthBand.Degrade, healthBand(40)); assertEquals(HealthBand.Critique, healthBand(39))
        assertEquals(HealthBand.Critique, healthBand(0))
    }
    @Test fun fromStatus_staleOrUnreachableOrNotConfigured_null() {
        assertNull(healthScoreFromStatus(null, false, true, now, 0, 100.0))
        assertNull(healthScoreFromStatus(allOk, false, false, now, 0, 100.0)) // unreachable
        assertNull(healthScoreFromStatus(allOk, true, true, Instant.parse("2026-12-18T14:00:00Z"), 0, 100.0)) // stale >5min
        val s = status(listOf(c("freebox"),c("home_assistant"),c("agent"),c("tapo",ok=false,metrics=mapOf("online" to 1.0,"total" to 3.0))))
        val h = healthScoreFromStatus(s, true, true, now, 1, 99.5)!!
        assertEquals(91, h.score) // -2 entities -2 tapo (1/3 online) -5 box =91
    }
    @Test fun scoreClampedAt0() {
        assertEquals(0, computeHealthScore(3,50,98.0,50)!!.score)
    }
}
