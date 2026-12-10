package fr.maison.reseau

import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StalenessTest {
    private val now = Instant.parse("2026-12-10T08:05:00Z")

    @Test
    fun isStale_false_at_exactly_5_minutes() {
        assertFalse(isStale(Instant.parse("2026-12-10T08:00:00Z"), now))
    }

    @Test
    fun isStale_true_at_5_minutes_1_second() {
        assertTrue(isStale(Instant.parse("2026-12-10T07:59:59Z"), now))
    }

    @Test
    fun parseInstantOrNull_accepts_offset_and_rejects_garbage() {
        assertTrue(parseInstantOrNull("2026-12-10T08:00:00+00:00") == Instant.parse("2026-12-10T08:00:00Z"))
        assertTrue(parseInstantOrNull("nope") == null)
    }

    @Test
    fun unparseable_timestamp_is_stale() {
        assertTrue(isStaleTimestamp("nope", now))
        assertFalse(isStaleTimestamp("2026-12-10T08:04:00+00:00", now))
    }
}
