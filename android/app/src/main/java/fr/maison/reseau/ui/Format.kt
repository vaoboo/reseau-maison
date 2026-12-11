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

/** "11:04" today, "hier 23:10" yesterday, "dd/MM HH:mm" otherwise; "—" when unparseable. */
fun formatSince(iso: String, zone: ZoneId, today: LocalDate): String {
    val local = parseInstantOrNull(iso)?.atZone(zone) ?: return DASH
    return when (local.toLocalDate()) {
        today -> local.format(HOUR_MINUTE)
        today.minusDays(1) -> "hier ${local.format(HOUR_MINUTE)}"
        else -> local.format(DAY_MONTH_HOUR_MINUTE)
    }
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
