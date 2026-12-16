package fr.maison.reseau.ui

import fr.maison.reseau.DayPoint
import fr.maison.reseau.SpeedDay
import fr.maison.reseau.parseInstantOrNull
import java.time.LocalDate
import java.time.ZoneId

data class DailyPointsSummary(val mean: Double, val max: Double)

/** Mean and maximum of the drawn daily values (null with no point): the figures above the speed curve. */
fun dailyPointsSummary(points: List<Double>): DailyPointsSummary? =
    if (points.isEmpty()) null else DailyPointsSummary(points.average(), points.max())

/** Pure chart maths, kept apart from drawing so it can be unit-tested. */
object ChartGeometry {
    /** Agent day buckets are Paris days: UTC timestamp -> Paris calendar date (null if unparseable). */
    fun parisDate(iso: String): LocalDate? =
        parseInstantOrNull(iso)?.atZone(ZoneId.of("Europe/Paris"))?.toLocalDate()

    fun scaleX(index: Int, count: Int, width: Float): Float =
        if (count <= 1) 0f else width * index / (count - 1)

    /** Max value at the top (y = 0); the middle when [min] == [max]. */
    fun scaleY(value: Double, min: Double, max: Double, height: Float): Float =
        if (max <= min) height / 2f else (height * (1.0 - (value - min) / (max - min))).toFloat()

    /** Continuous runs of non-null values as (index, value); a null leaves a gap. */
    fun segments(values: List<Double?>): List<List<Pair<Int, Double>>> {
        val out = mutableListOf<List<Pair<Int, Double>>>()
        var current = mutableListOf<Pair<Int, Double>>()
        values.forEachIndexed { i, v ->
            if (v == null) {
                if (current.isNotEmpty()) { out += current; current = mutableListOf() }
            } else current += i to v
        }
        if (current.isNotEmpty()) out += current
        return out
    }

    /** Top of the speed axis: the maximum rounded up to its leading digit (58 -> 60); 10 when unknown. */
    fun axisTop(max: Double?): Double {
        if (max == null || max <= 0.0) return 10.0
        val magnitude = Math.pow(10.0, Math.floor(Math.log10(max)))
        return Math.ceil(max / magnitude) * magnitude
    }

    /** Continuous runs of (x, y) pixel points over [width] x [height], axis from 0 to [top]; a null leaves a gap. */
    fun points(values: List<Double?>, top: Double, width: Float, height: Float): List<List<Pair<Float, Float>>> =
        segments(values).map { seg ->
            seg.map { (i, v) -> scaleX(i, values.size, width) to scaleY(v, 0.0, top, height) }
        }

    /** One slot per day of the period ending at [end]: the day's average download rate, null if not measured. */
    fun dailyAverages(daily: List<SpeedDay>, days: Int, end: LocalDate): List<Double?> {
        val byDate = daily.associate { it.date to it.rateDown?.avg }
        return List(days) { i -> byDate[end.minusDays((days - 1 - i).toLong()).toString()] }
    }

    /** Start, middle and end dates of a period of [days] days ending at [end]. */
    fun axisDates(end: LocalDate, days: Int): List<LocalDate> {
        val start = end.minusDays((days - 1).toLong())
        return listOf(start, start.plusDays((days / 2).toLong()), end)
    }

    /** Indexes (0 = oldest) of the days of the period that contain an outage (availability under 100 %). */
    fun downDays(daily: List<DayPoint>, days: Int, end: LocalDate): Set<Int> {
        val byDate = daily.associate { it.date to it.availabilityPct }
        return (0 until days).filter { i ->
            (byDate[end.minusDays((days - 1 - i).toLong()).toString()] ?: 100.0) < 100.0
        }.toSet()
    }

    /** Indexes of the days of the period with no measure at all. */
    fun unknownDays(daily: List<DayPoint>, days: Int, end: LocalDate): Set<Int> {
        val byDate = daily.associate { it.date to it.availabilityPct }
        return (0 until days).filter { i -> byDate[end.minusDays((days - 1 - i).toLong()).toString()] == null }.toSet()
    }

    /** Days of the period with a measure, partial days included: the measured bars of the strip (V3.2-18). */
    fun measuredDays(daily: List<DayPoint>, days: Int, end: LocalDate): Int = days - unknownDays(daily, days, end).size

    /** Fewest measured days for the speed curve to be drawn: 7, or half of a shorter period (V3.2-18). */
    fun speedChartMinDays(days: Int): Int = minOf(7, (days + 1) / 2)
}
