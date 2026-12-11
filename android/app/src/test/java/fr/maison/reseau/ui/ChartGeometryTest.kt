package fr.maison.reseau.ui

import fr.maison.reseau.DayPoint
import fr.maison.reseau.Range
import fr.maison.reseau.SpeedDay
import fr.maison.reseau.ui.Thresholds.Level
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartGeometryTest {
    @Test
    fun scaleX_first_at_zero_last_at_width() {
        assertEquals(0f, ChartGeometry.scaleX(0, 5, 200f), 0.001f)
        assertEquals(200f, ChartGeometry.scaleX(4, 5, 200f), 0.001f)
        assertEquals(100f, ChartGeometry.scaleX(2, 5, 200f), 0.001f)
    }

    @Test
    fun scaleY_inverts_axis_and_centers_when_flat() {
        assertEquals(0f, ChartGeometry.scaleY(10.0, 0.0, 10.0, 100f), 0.001f)
        assertEquals(100f, ChartGeometry.scaleY(0.0, 0.0, 10.0, 100f), 0.001f)
        assertEquals(50f, ChartGeometry.scaleY(7.0, 7.0, 7.0, 100f), 0.001f)
    }

    @Test
    fun segments_split_on_null() {
        val s = ChartGeometry.segments(listOf(1.0, 2.0, null, 4.0))
        assertEquals(2, s.size)
        assertEquals(listOf(0 to 1.0, 1 to 2.0), s[0])
        assertEquals(listOf(3 to 4.0), s[1])
    }

    @Test
    fun parisDate_rolls_over_after_utc_evening() {
        assertEquals(java.time.LocalDate.of(2026, 12, 10), ChartGeometry.parisDate("2026-12-09T23:30:00Z"))
    }

    @Test
    fun axisTop_rounds_the_maximum_up() {
        assertEquals(60.0, ChartGeometry.axisTop(58.0), 0.0001)
        assertEquals(1000.0, ChartGeometry.axisTop(940.0), 0.0001)
        assertEquals(10.0, ChartGeometry.axisTop(null), 0.0001)
    }

    @Test
    fun points_spread_over_width_with_gap_for_missing_day() {
        val segs = ChartGeometry.points(listOf(0.0, 60.0, null, 30.0, 30.0), 60.0, 400f, 100f)
        assertEquals(2, segs.size)
        assertEquals(listOf(0f to 100f, 100f to 0f), segs[0])
        assertEquals(listOf(300f to 50f, 400f to 50f), segs[1])
    }

    @Test
    fun dailyAverages_has_one_slot_per_day_null_when_unmeasured() {
        val daily = listOf(
            SpeedDay("2026-12-08", rateDown = Range(avg = 40.0)),
            SpeedDay("2026-12-10", rateDown = Range(avg = 58.0)),
        )
        val v = ChartGeometry.dailyAverages(daily, 4, java.time.LocalDate.of(2026, 12, 10))
        assertEquals(listOf(null, 40.0, null, 58.0), v)
    }

    @Test
    fun axisDates_start_middle_end() {
        val end = java.time.LocalDate.of(2026, 12, 10)
        assertEquals(
            listOf(java.time.LocalDate.of(2026, 10, 12), java.time.LocalDate.of(2026, 11, 11), end),
            ChartGeometry.axisDates(end, 60),
        )
    }

    @Test
    fun downDays_flags_days_under_100_percent() {
        val daily = listOf(DayPoint("2026-12-09", 100.0), DayPoint("2026-12-10", 98.0))
        assertEquals(setOf(3), ChartGeometry.downDays(daily, 4, java.time.LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun measuredDays_counts_the_days_of_the_strip_with_a_measure() {
        // V3.2-18 (G4): the days the strip shows as measured, partial days included.
        val end = java.time.LocalDate.of(2026, 12, 10)
        val daily = listOf(DayPoint("2026-12-09", 0.0), DayPoint("2026-12-10", 40.0), DayPoint("2026-12-08", null))
        assertEquals(2, ChartGeometry.measuredDays(daily, 60, end))
        assertEquals(0, ChartGeometry.measuredDays(emptyList(), 7, end))
        // A day outside the period does not count.
        assertEquals(1, ChartGeometry.measuredDays(daily + DayPoint("2026-10-01", 100.0), 1, end))
    }

    @Test
    fun speedChartMinDays_is_7_or_half_a_short_period() {
        // V3.2-18 (G3): under this many measured days the curve is replaced by a message.
        assertEquals(7, ChartGeometry.speedChartMinDays(60))
        assertEquals(7, ChartGeometry.speedChartMinDays(30))
        assertEquals(4, ChartGeometry.speedChartMinDays(7))
    }
}
