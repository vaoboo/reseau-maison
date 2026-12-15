package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBannerTest {
    private val now = Instant.parse("2026-12-10T13:02:10Z")
    private fun c(id: String, ok: Boolean = true, at: String = "2026-12-10T13:02:00+00:00", metrics: Map<String, Double> = emptyMap()) =
        ComponentStatus(id, id, ok, null, metrics, at)
    private val countedIds = listOf("freebox", "home_assistant", "agent")
    private fun status(l: List<ComponentStatus>) = StatusResponse("2026-12-10T13:02:00+00:00", l)
    private val allOk = status(countedIds.map { c(it) })
    private val detail = "3 composants · mis à jour à 14:02"

    @Test
    fun allOnline() {
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail), homeBanner(allOk, vpn = true, agentReachable = true, now = now))
    }

    @Test
    fun oneDown_namesTheComponent() {
        val s = status(listOf(c("freebox"), c("home_assistant", ok = false), c("agent")))
        assertEquals(HomeBannerModel(StatusLevel.Error, "Home Assistant indisponible", detail), homeBanner(s, true, true, now))
        val f = status(listOf(c("freebox", ok = false), c("home_assistant"), c("agent")))
        assertEquals("Freebox indisponible", homeBanner(f, true, true, now).title)
    }

    @Test
    fun oneTapoDown_keepsTheBannerGreen() {
        val s = status(listOf(c("freebox"), c("home_assistant"), c("tapo", ok = false, metrics = mapOf("online" to 3.0, "total" to 4.0)), c("agent")))
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail), homeBanner(s, true, true, now))
    }

    @Test
    fun severalDown_namesThemInTheDetail_withoutBreakingANameAcrossLines() {
        val s = status(listOf(c("freebox", ok = false), c("home_assistant", ok = false), c("agent")))
        val b = homeBanner(s, true, true, now)
        assertEquals("2 composants indisponibles", b.title)
        assertEquals("Freebox, Home\u00A0Assistant · mis à jour à 14:02", b.detail)
    }

    @Test
    fun outsideTheCountedThree_neitherDegradeNorInflateTheBanner() {
        val s = status(
            listOf(
                c("freebox"),
                c("home_assistant"),
                c("agent"),
                c("tapo", ok = false, metrics = mapOf("online" to 3.0, "total" to 4.0)),
                c("meross:switch_1"),
                c("ha:media_player_1"),
                c("net:aa_bb_cc"),
            ),
        )
        val b = homeBanner(s, true, true, now)
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", "3 composants · mis à jour à 14:02"), b)
    }

    @Test
    fun bannerComponents_keepsOnlyTheCountedIds() {
        val s = status(listOf(c("freebox"), c("tapo"), c("agent"), c("meross:switch_1")))
        assertEquals(listOf(c("freebox"), c("agent")), bannerComponents(s))
    }

    @Test
    fun staleOutsideTheCountedThree_isIgnored() {
        val s = status(
            listOf(
                c("freebox"),
                c("home_assistant"),
                c("agent"),
                c("tapo", at = "2026-12-10T12:50:00+00:00"),
            ),
        )
        val b = homeBanner(s, true, true, now)
        assertEquals(HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail), b)
    }

    @Test
    fun staleCountedWithAFreshOutside_reportsStale() {
        val s = status(
            listOf(
                c("freebox", at = "2026-12-10T12:51:00+00:00"),
                c("home_assistant", at = "2026-12-10T12:51:00+00:00"),
                c("agent", at = "2026-12-10T12:51:00+00:00"),
                c("tapo", at = "2026-12-10T13:02:00+00:00"),
            ),
        )
        val b = homeBanner(s, true, true, Instant.parse("2026-12-10T13:03:00Z"))
        assertEquals(HomeBannerModel(StatusLevel.Unknown, "Données périmées", "Dernier contrôle à 13:51 (il y a 12 min)"), b)
    }

    @Test
    fun tapoChip() {
        assertEquals("1 hors ligne", tapoChipText(3, 4))
        assertEquals("Hors ligne", tapoChipText(0, 4))
        assertEquals("En ligne", tapoChipText(4, 4))
    }

    @Test
    fun tapoSheet_listsOfflineDevicesByName_thenTheOthers() {
        val m = tapoSheet(listOf("switch.b", "switch.c"), online = 6, total = 8, names = mapOf("switch.b" to "Prise du bureau"))
        assertEquals(listOf("Prise du bureau", "switch.c"), m.offline)
        assertEquals("6 autres en ligne", m.othersLine)
        assertEquals(true, m.detailKnown)
    }

    @Test
    fun tapoSheet_withoutTheListFromAnOlderAgent() {
        val m = tapoSheet(emptyList(), online = 3, total = 4, names = emptyMap())
        assertEquals(false, m.detailKnown)
        assertEquals(emptyList<String>(), m.offline)
    }

    @Test
    fun tapoSheet_allOnline() {
        val m = tapoSheet(emptyList(), online = 4, total = 4, names = emptyMap())
        assertEquals(true, m.detailKnown)
        assertEquals("4 en ligne", m.othersLine)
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
    fun staleData_givesTheTimeAndAgeOfTheLastCheck() {
        val old = status(countedIds.map { c(it, at = "2026-12-10T12:51:00+00:00") })
        val b = homeBanner(old, true, true, Instant.parse("2026-12-10T13:03:00Z"))
        assertEquals(HomeBannerModel(StatusLevel.Unknown, "Données périmées", "Dernier contrôle à 13:51 (il y a 12 min)"), b)
    }

    @Test
    fun unreachable_withTheLastResponseTime() {
        val b = homeBanner(allOk, vpn = true, agentReachable = false, now = now, lastResponseAt = Instant.parse("2026-12-10T12:58:00Z"))
        assertEquals("Le PC ou l'agent est peut-être arrêté · dernière réponse à 13:58", b.detail)
        val noVpn = homeBanner(allOk, vpn = false, agentReachable = false, now = now, lastResponseAt = Instant.parse("2026-12-10T12:58:00Z"))
        assertEquals("Le VPN est coupé ou l'agent est arrêté · dernière réponse à 13:58", noVpn.detail)
    }

    @Test
    fun unreachable_withoutLastResponse_keepsTheDetail() {
        assertEquals("Le PC ou l'agent est peut-être arrêté", homeBanner(null, vpn = true, agentReachable = false, now = now).detail)
    }

    @Test
    fun staleData_isUnknown() {
        val old = status(countedIds.map { c(it, at = "2026-12-10T12:50:00+00:00") })
        assertEquals(StatusLevel.Unknown, homeBanner(old, true, true, now).level)
    }
}
