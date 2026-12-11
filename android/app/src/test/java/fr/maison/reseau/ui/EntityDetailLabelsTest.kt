package fr.maison.reseau.ui

import fr.maison.reseau.typeLabel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class EntityDetailLabelsTest {
    private val paris = ZoneId.of("Europe/Paris")
    private val now = Instant.parse("2026-12-10T13:04:00Z")
    private val today = LocalDate.of(2026, 12, 10)

    @Test
    fun since_line_gives_the_local_time_and_the_elapsed_duration() {
        assertEquals("depuis 11:04 · il y a 3 h", sinceLine("2026-12-10T10:04:00Z", paris, now))
        assertEquals("—", sinceLine("n'importe quoi", paris, now))
        assertEquals("depuis 15:04 · il y a 0 s", sinceLine("2026-12-10T14:04:00Z", paris, now))
    }

    @Test
    fun ongoing_outage_today() {
        assertEquals("Aujourd'hui, depuis 11:04", outageTitle("2026-12-10T10:04:00Z", null, paris, today))
        assertEquals("En cours · 3 h", ongoingText(10_800))
    }

    @Test
    fun finished_outage_uses_a_short_date_and_local_hours() {
        assertEquals("5 déc., de 02:10 à 13:30", outageTitle("2026-12-05T01:10:00Z", "2026-12-05T12:30:00Z", paris, today))
        assertEquals("Hier, de 23:30 à aujourd'hui 00:20", outageTitle("2026-12-09T22:30:00Z", "2026-12-09T23:20:00Z", paris, today))
        assertEquals("11 h 20", outageDuration(40_800, null, ongoing = false))
    }

    @Test
    fun duration_line_carries_the_translated_end_reason() {
        assertEquals("25 min · revenue", outageDuration(1_500, "recovered", ongoing = false))
        assertEquals("25 min", outageDuration(1_500, null, ongoing = false))
    }

    @Test
    fun type_label_is_french_then_the_domain() {
        assertEquals("Prise (switch)", typeLabel("switch"))
        assertEquals("Zone (zone)", typeLabel("zone"))
        assertEquals("custom_domain", typeLabel("custom_domain"))
    }
}
