package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeBannerTest {
    private val now = Instant.parse("2026-12-10T08:05:00Z")
    private fun c(id: String, ok: Boolean = true, at: String = "2026-12-10T08:04:50+00:00") =
        ComponentStatus(id, id, ok, null, emptyMap(), at)
    private val four = listOf("freebox", "home_assistant", "tapo", "agent")

    @Test
    fun allOnline_when_all_ok_and_fresh() {
        assertEquals(HomeBanner.AllOnline, homeBanner(four.map { c(it) }, now))
    }

    @Test
    fun problems_counts_offline_components() {
        val l = listOf(c("freebox"), c("home_assistant", ok = false), c("tapo", ok = false), c("agent"))
        assertEquals(HomeBanner.Problems(2), homeBanner(l, now))
    }

    @Test
    fun stale_when_last_check_older_than_5_minutes() {
        assertEquals(HomeBanner.Stale, homeBanner(four.map { c(it, at = "2026-12-10T07:59:00+00:00") }, now))
    }

    @Test
    fun empty_when_no_components() {
        assertEquals(HomeBanner.Empty, homeBanner(emptyList(), now))
    }
}
