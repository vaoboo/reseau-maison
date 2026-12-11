package fr.maison.reseau.ui

import fr.maison.reseau.DayPoint
import fr.maison.reseau.Outage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaySheetTest {
    private val paris = ZoneId.of("Europe/Paris")

    @Test
    fun days_under_100_most_recent_first() {
        val daily = listOf(
            DayPoint("2026-12-03", 97.0),
            DayPoint("2026-12-04", 100.0),
            DayPoint("2026-12-05", 98.6),
            DayPoint("2026-12-06", null),
            DayPoint("not-a-date", 50.0),
        )
        val days = daysWithOutage(daily)
        assertEquals(listOf(LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 3)), days.map { it.date })
        assertEquals("5 déc. · 98,6\u00A0%", dayEntryText(days.first()))
    }

    @Test
    fun no_day_under_100_gives_an_empty_list() {
        assertTrue(daysWithOutage(listOf(DayPoint("2026-12-04", 100.0), DayPoint("2026-12-05", null))).isEmpty())
        assertTrue(daysWithOutage(emptyList()).isEmpty())
    }

    @Test
    fun outages_of_a_day_are_those_overlapping_it_in_paris_time() {
        val now = Instant.parse("2026-12-10T12:00:00Z")
        val night = Outage("2026-12-04T22:30:00Z", "2026-12-05T00:20:00Z")      // 23:30 on the 4th to 01:20 on the 5th
        val morning = Outage("2026-12-05T01:10:00Z", "2026-12-05T12:30:00Z")
        val other = Outage("2026-12-06T08:00:00Z", "2026-12-06T08:10:00Z")
        val ongoing = Outage("2026-12-09T20:00:00Z", null)
        val broken = Outage("garbage", null)
        val all = listOf(ongoing, other, morning, night, broken)
        assertEquals(listOf(morning, night), outagesOnDay(all, LocalDate.of(2026, 12, 5), paris, now))
        assertEquals(listOf(night), outagesOnDay(all, LocalDate.of(2026, 12, 4), paris, now))
        assertEquals(listOf(ongoing), outagesOnDay(all, LocalDate.of(2026, 12, 10), paris, now))
        assertTrue(outagesOnDay(all, LocalDate.of(2026, 12, 7), paris, now).isEmpty())
    }
}
