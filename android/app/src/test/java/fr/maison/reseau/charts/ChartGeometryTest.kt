package fr.maison.reseau.charts

import fr.maison.reseau.DayPoint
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
    fun stripCells_has_exactly_days_cells_with_unknown_for_missing() {
        val daily = listOf(DayPoint("2026-12-08", 100.0), DayPoint("2026-12-10", 96.0))
        val cells = ChartGeometry.stripCells(daily, 4)
        assertEquals(listOf(Level.Unknown, Level.Good, Level.Unknown, Level.Warn), cells)
        assertEquals(7, ChartGeometry.stripCells(emptyList(), 7).size)
    }

    @Test
    fun parisDate_rolls_over_after_utc_evening() {
        assertEquals(java.time.LocalDate.of(2026, 12, 10), ChartGeometry.parisDate("2026-12-09T23:30:00Z"))
    }
}
