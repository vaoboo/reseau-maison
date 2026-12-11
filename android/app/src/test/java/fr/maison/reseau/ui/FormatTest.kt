package fr.maison.reseau.ui

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 12, 10)

    @Test
    fun durations() {
        assertEquals("45 s", formatDuration(45))
        assertEquals("5 min", formatDuration(300))
        assertEquals("1 h", formatDuration(3600))
        assertEquals("1 h 50", formatDuration(6600))
        assertEquals("3 j 12 h", formatDuration(302400))
        assertEquals("0 s", formatDuration(0))
    }

    @Test
    fun percentages_and_rates() {
        assertEquals("99,8\u00A0%", formatPct(99.8))
        assertEquals("94,2\u00A0%", formatPct(94.2))
        assertEquals("—", formatPct(null))
        assertEquals("41\u00A0Mb/s", formatMbps(41.3))
        assertEquals("—", formatMbps(null))
    }

    @Test
    fun line_rates() {
        assertEquals("1\u00A0Gb/s", formatLineRate(1000.0))
        assertEquals("8\u00A0Gb/s", formatLineRate(8000.0))
        assertEquals("2,5\u00A0Gb/s", formatLineRate(2500.0))
        assertEquals("940\u00A0Mb/s", formatLineRate(940.0))
        assertEquals(null, formatLineRate(null))
    }

    @Test
    fun coverage_notes() {
        assertEquals("mesuré sur 2 j sur 60", coverageNote(3.3, 60))
        assertEquals("mesuré sur 1 j sur 60", coverageNote(0.1, 60))
        assertEquals(null, coverageNote(96.0, 60))
        assertEquals(null, coverageNote(null, 60))
        assertEquals(null, coverageNote(100.0, 7))
    }

    @Test
    fun coverageNote_counts_the_measured_days_of_the_strip() {
        // V3.2-18 (G4): 1,9 % of 60 days rounds to 1, but the strip shows 2 measured days.
        assertEquals("mesuré sur 2 j sur 60", coverageNote(1.9, 60, measuredDays = 2))
        assertEquals("mesuré sur 1 j sur 60", coverageNote(0.5, 60, measuredDays = 0))
        assertEquals(null, coverageNote(96.0, 60, measuredDays = 58))
        assertEquals(null, coverageNote(null, 60, measuredDays = 2))
    }

    @Test
    fun downtimeNote_on_the_measured_days_when_coverage_is_partial() {
        // V3.2-18 (G5): downtime over the measured days, not over the whole period.
        assertEquals("≈ 13 h 15 d'arrêt sur 2 j mesurés", downtimeNote(47_700, 60, measuredDays = 2))
        assertEquals("≈ 5 min d'arrêt sur 1 j mesuré", downtimeNote(300, 60, measuredDays = 1))
        assertEquals("Aucun arrêt sur 2 j mesurés", downtimeNote(0, 30, measuredDays = 2))
        assertEquals("≈ 1 min d'arrêt sur 60 jours", downtimeNote(40, 60, measuredDays = 60))
        // No measured day at all: the period is kept.
        assertEquals("Aucun arrêt sur 7 jours", downtimeNote(0, 7, measuredDays = 0))
    }

    @Test
    fun line_rate_ranges() {
        assertEquals("1\u00A0Gb/s (stable)", lineRateRange(1000.0, 1000.0))
        assertEquals("940\u00A0Mb/s à 1\u00A0Gb/s", lineRateRange(940.0, 1000.0))
        assertEquals("1\u00A0Gb/s", lineRateRange(null, 1000.0))
        assertEquals(null, lineRateRange(null, null))
    }

    @Test
    fun since_today_and_yesterday() {
        assertEquals("11:04", formatSince("2026-12-10T10:04:00Z", paris, today))
        assertEquals("hier 23:10", formatSince("2026-12-09T22:10:00Z", paris, today))
        assertEquals("—", formatSince("garbage", paris, today))
    }

    @Test
    fun short_dates_and_outage_notes() {
        assertEquals("10 déc.", formatShortDate(LocalDate.of(2026, 12, 10)))
        assertEquals("1 mars", formatShortDate(LocalDate.of(2026, 3, 1)))
        assertEquals("2 coupures · la plus longue : 1 h 50", outageNote(2, 6600))
        assertEquals("1 coupure · 1 h 20", outageNote(1, 4800))
        assertEquals("Aucune coupure", outageNote(0, 0))
    }

    @Test
    fun downtime_notes_round_up_to_the_minute() {
        assertEquals("≈ 1 h 26 d'arrêt sur 30 jours", downtimeNote(5160, 30))
        assertEquals("Aucun arrêt sur 7 jours", downtimeNote(0, 7))
        assertEquals("≈ 1 min d'arrêt sur 60 jours", downtimeNote(40, 60))
        assertEquals("≈ 2 min d'arrêt sur 60 jours", downtimeNote(61, 60))
        assertEquals("≈ 3 j 12 h d'arrêt sur 60 jours", downtimeNote(302_400, 60))
    }
}
