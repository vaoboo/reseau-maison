package fr.maison.reseau.ui

import fr.maison.reseau.endReasonText
import fr.maison.reseau.parseInstantOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val HOUR_MINUTE = DateTimeFormatter.ofPattern("HH:mm")

/** "depuis 11:04 · il y a 3 h" for a state change at [iso]; "—" when unparseable. */
fun sinceLine(iso: String, zone: ZoneId, now: Instant): String {
    val start = parseInstantOrNull(iso) ?: return "—"
    val elapsed = Duration.between(start, now).seconds.coerceAtLeast(0)
    return "depuis ${formatSince(iso, zone, now.atZone(zone).toLocalDate())} · il y a ${formatDuration(elapsed)}"
}

private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Aujourd'hui"
    today.minusDays(1) -> "Hier"
    else -> formatShortDate(date)
}

/**
 * "Aujourd'hui, depuis 11:04" (ongoing), "5 déc., de 02:10 à 13:30"; an end on another day is spelled out
 * ("de 23:30 à aujourd'hui 00:20").
 */
fun outageTitle(startedAt: String, endedAt: String?, zone: ZoneId, today: LocalDate): String {
    val start = parseInstantOrNull(startedAt)?.atZone(zone) ?: return "—"
    val day = dayLabel(start.toLocalDate(), today)
    val from = start.format(HOUR_MINUTE)
    if (endedAt == null) return "$day, depuis $from"
    val end = parseInstantOrNull(endedAt)?.atZone(zone) ?: return "$day, depuis $from"
    val to = if (end.toLocalDate() == start.toLocalDate()) end.format(HOUR_MINUTE)
    else "${dayLabel(end.toLocalDate(), today).replaceFirstChar { it.lowercase() }} ${end.format(HOUR_MINUTE)}"
    return "$day, de $from à $to"
}

fun ongoingText(durationS: Long): String = "En cours · ${formatDuration(durationS)}"

/** Second line of a finished outage: "11 h 20" plus the translated end reason when there is one. */
fun outageDuration(durationS: Long, endReason: String?, ongoing: Boolean): String =
    if (ongoing) ongoingText(durationS)
    else listOfNotNull(formatDuration(durationS), endReasonText(endReason)).joinToString(" · ")
