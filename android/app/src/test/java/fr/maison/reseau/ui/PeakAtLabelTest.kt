package fr.maison.reseau.ui

import fr.maison.reseau.SpeedSummary
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeakAtLabelTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val today = LocalDate.of(2026, 12, 10)

    @Test fun todayShowsTheTimeOnly() {
        assertEquals("14:02", peakAtLabel("2026-12-10T13:02:00Z", zone, today))
    }

    @Test fun anotherDayKeepsTheDate() {
        assertEquals("hier 23:10", peakAtLabel("2026-12-09T22:10:00Z", zone, today))
        assertEquals("08/12 09:30", peakAtLabel("2026-12-08T08:30:00Z", zone, today))
    }

    @Test fun absentOrUnreadablePeakHasNoLabel() {
        assertNull(peakAtLabel(null, zone, today))
        assertNull(peakAtLabel("pas une date", zone, today))
    }

    @Test fun summaryReadsMaxAtAndDefaultsToNull() {
        val json = Json { ignoreUnknownKeys = true }
        val withPeak = json.decodeFromString<SpeedSummary>(
            """{"rate_down_mbps":{"avg":41.0,"min":2.0,"max":612.0},"max_at":"2026-12-10T13:02:00Z"}""",
        )
        assertEquals("2026-12-10T13:02:00Z", withPeak.maxAt)
        // Old agent: no max_at, the app must not fail and shows no stamp.
        val oldAgent = json.decodeFromString<SpeedSummary>("""{"rate_down_mbps":{"avg":41.0}}""")
        assertNull(oldAgent.maxAt)
    }
}
