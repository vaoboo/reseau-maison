package fr.maison.reseau.charts

import fr.maison.reseau.DayPoint
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.parseInstantOrNull
import java.time.LocalDate
import java.time.ZoneId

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

    /** [days] cells ending at [end] (default: latest date of [daily]); absent days are Unknown. */
    fun stripCells(daily: List<DayPoint>, days: Int, end: LocalDate? = null): List<Thresholds.Level> {
        val byDate = daily.associate { it.date to it.availabilityPct }
        val last = end ?: daily.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }.maxOrNull()
            ?: return List(days) { Thresholds.Level.Unknown }
        return List(days) { i -> Thresholds.level(byDate[last.minusDays((days - 1 - i).toLong()).toString()]) }
    }
}
