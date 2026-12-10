package fr.maison.reseau

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StalenessTest {
    private val now = Instant.parse("2026-12-10T08:05:00Z")

    @Test
    fun newestCheckedAt_is_the_latest_component_time_ignoring_unparseable() {
        fun c(at: String) = ComponentStatus("x", "X", true, null, emptyMap(), at)
        val list = listOf(
            c("2026-12-10T08:00:00+00:00"), c("garbage"), c("2026-12-10T09:30:00+01:00"),
        )
        assertEquals(Instant.parse("2026-12-10T08:30:00Z"), newestCheckedAt(list))
        assertEquals(null, newestCheckedAt(emptyList()))
        assertEquals(null, newestCheckedAt(listOf(c("garbage"))))
    }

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

    private fun comp(ok: Boolean, at: String) =
        ComponentStatus("x", "X", ok, null, emptyMap(), at)

    @Test
    fun rowAppearance_cases() {
        val fresh = "2026-12-10T08:04:00+00:00"
        val old = "2026-12-10T07:00:00+00:00"
        assertEquals(RowAppearance(false, RowDot.Green), rowAppearance(comp(true, fresh), now, false))
        assertEquals(RowAppearance(true, RowDot.Grey), rowAppearance(comp(true, old), now, false))
        assertEquals(RowAppearance(true, RowDot.Grey), rowAppearance(comp(true, fresh), now, true))
        assertEquals(RowAppearance(false, RowDot.Red), rowAppearance(comp(false, fresh), now, false))
    }
}
