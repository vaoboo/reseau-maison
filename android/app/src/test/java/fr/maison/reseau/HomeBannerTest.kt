package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBannerTest {
    private val now = Instant.parse("2026-12-10T13:02:10Z")
    private fun c(id: String, ok: Boolean = true, at: String = "2026-12-10T13:02:00+00:00") =
        ComponentStatus(id, id, ok, null, emptyMap(), at)
    private val four = listOf("freebox", "home_assistant", "tapo", "agent")
    private fun status(l: List<ComponentStatus>) = StatusResponse("2026-12-10T13:02:00+00:00", l)
    private val allOk = status(four.map { c(it) })
    private val detail = "4 composants · mis à jour à 14:02"

    @Test
    fun allOnline() {
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail), homeBanner(allOk, vpn = true, agentReachable = true, now = now))
    }

    @Test
    fun oneDown() {
        val s = status(listOf(c("freebox"), c("home_assistant", ok = false), c("tapo"), c("agent")))
        assertEquals(HomeBannerModel(StatusLevel.Error, "1 composant indisponible", detail), homeBanner(s, true, true, now))
    }

    @Test
    fun severalDown() {
        val s = status(listOf(c("freebox"), c("home_assistant", ok = false), c("tapo", ok = false), c("agent")))
        assertEquals("2 composants indisponibles", homeBanner(s, true, true, now).title)
    }

    @Test
    fun agentUnreachable() {
        val b = homeBanner(allOk, vpn = true, agentReachable = false, now = now)
        assertEquals(StatusLevel.Error, b.level)
        assertEquals("Impossible de joindre l'agent", b.title)
    }

    @Test
    fun vpnOffAndUnreachable() {
        assertEquals("Impossible de joindre l'agent", homeBanner(null, vpn = false, agentReachable = false, now = now).title)
    }

    @Test
    fun vpnOffButReachable_isNormalBanner() {
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail), homeBanner(allOk, vpn = false, agentReachable = true, now = now))
    }

    @Test
    fun staleData_isUnknown() {
        val old = status(four.map { c(it, at = "2026-12-10T12:50:00+00:00") })
        assertEquals(StatusLevel.Unknown, homeBanner(old, true, true, now).level)
    }
}
