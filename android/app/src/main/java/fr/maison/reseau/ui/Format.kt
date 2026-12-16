package fr.maison.reseau.ui

import fr.maison.reseau.parseInstantOrNull
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DASH = "—"
private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")
private val DAY_MONTH_HOUR_MINUTE = DateTimeFormatter.ofPattern("dd/MM HH:mm")

/** 45 -> "45 s", 300 -> "5 min", 6600 -> "1 h 50", 302400 -> "3 j 12 h". */
fun formatDuration(seconds: Long): String {
    val s = seconds.coerceAtLeast(0)
    val days = s / 86_400
    val hours = s % 86_400 / 3_600
    val minutes = s % 3_600 / 60
    return when {
        s < 60 -> "$s s"
        s < 3_600 -> "$minutes min"
        s < 86_400 -> if (minutes == 0L) "$hours h" else "$hours h ${minutes.toString().padStart(2, '0')}"
        else -> if (hours == 0L) "$days j" else "$days j $hours h"
    }
}

fun formatDuration(seconds: Int): String = formatDuration(seconds.toLong())

fun formatPct(value: Double?): String =
    if (value == null) DASH else String.format(Locale.FRANCE, "%.1f\u00A0%%", value)

fun formatMbps(value: Double?): String =
    if (value == null) DASH else String.format(Locale.FRANCE, "%.0f\u00A0Mb/s", value)

/** Line (sync) rate: "940 Mb/s" under 1000, "1 Gb/s", "2,5 Gb/s" from 1000; null when absent. */
fun formatLineRate(mbps: Double?): String? {
    if (mbps == null) return null
    if (mbps < 1000) return formatMbps(mbps)
    val gbps = Math.round(mbps / 100.0) / 10.0
    val text = if (gbps % 1.0 == 0.0) gbps.toLong().toString() else String.format(Locale.FRANCE, "%.1f", gbps)
    return "$text\u00A0Gb/s"
}

/** "1 Gb/s (stable)" when min = max, "940 Mb/s à 1 Gb/s" otherwise; one bound alone; null when both are absent. */
fun lineRateRange(min: Double?, max: Double?): String? {
    val lo = formatLineRate(min)
    val hi = formatLineRate(max)
    return when {
        lo == null || hi == null -> hi ?: lo
        lo == hi -> "$hi (stable)"
        else -> "$lo à $hi"
    }
}

/**
 * Partial history note: "mesuré sur 2 j sur 60" when under 95 % of the window was observed; else null.
 * The day count is [measuredDays] (the measured bars of the strip, V3.2-18) when given, otherwise
 * [observedPct] rounded to days; at least 1.
 */
fun coverageNote(observedPct: Double?, days: Int, measuredDays: Int? = null): String? {
    if (observedPct == null || observedPct >= 95.0) return null
    val observed = (measuredDays?.toLong() ?: Math.round(observedPct * days / 100.0)).coerceIn(1, days.toLong())
    return "mesuré sur $observed j sur $days"
}

/** "11:04" today, "hier 23:10" yesterday, "dd/MM HH:mm" otherwise; "—" when unparseable. */
fun formatSince(iso: String, zone: ZoneId, today: LocalDate): String {
    val local = parseInstantOrNull(iso)?.atZone(zone) ?: return DASH
    return when (local.toLocalDate()) {
        today -> local.format(HOUR_MINUTE)
        today.minusDays(1) -> "hier ${local.format(HOUR_MINUTE)}"
        else -> local.format(DAY_MONTH_HOUR_MINUTE)
    }
}

/**
 * Short stamp of the instantaneous peak under its figure (« 14:02 » on the last day, « hier 23:10 »,
 * « 08/12 09:30 »); null when the agent gives none (old agent) or it is unreadable (VAO-23).
 */
fun peakAtLabel(maxAt: String?, zone: ZoneId, today: LocalDate): String? {
    if (maxAt == null) return null
    return formatSince(maxAt, zone, today).takeUnless { it == DASH }
}

private val SHORT_MONTHS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

/** "10 déc.", "1 mars". */
fun formatShortDate(date: LocalDate): String = "${date.dayOfMonth} ${SHORT_MONTHS[date.monthValue - 1]}"

/** "2 coupures · la plus longue : 1 h 50", "1 coupure · 1 h 20", "Aucune coupure". */
fun outageNote(count: Int, longestSeconds: Long): String = when (count) {
    0 -> "Aucune coupure"
    1 -> "1 coupure · ${formatDuration(longestSeconds)}"
    else -> "$count coupures · la plus longue : ${formatDuration(longestSeconds)}"
}

/**
 * "≈ 1 h 26 d'arrêt sur 30 jours" (rounded up to the minute), "Aucun arrêt sur 7 jours". With a partial coverage
 * the caller passes the [measuredDays] (from 1 to days - 1): "≈ 13 h 15 d'arrêt sur 2 j mesurés" (V3.2-18).
 */
fun downtimeNote(totalDowntimeS: Long, days: Int, measuredDays: Int = days): String {
    val over = if (measuredDays in 1 until days) {
        "$measuredDays j ${if (measuredDays == 1) "mesuré" else "mesurés"}"
    } else "$days jours"
    if (totalDowntimeS <= 0) return "Aucun arrêt sur $over"
    val rounded = (totalDowntimeS + 59) / 60 * 60
    return "≈ ${formatDuration(rounded)} d'arrêt sur $over"
}
