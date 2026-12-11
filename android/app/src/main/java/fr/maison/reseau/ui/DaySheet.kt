package fr.maison.reseau.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.DayPoint
import fr.maison.reseau.Outage
import fr.maison.reseau.R
import fr.maison.reseau.parseInstantOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A day of a strip with an outage: its date and availability (under 100 %). */
data class DayEntry(val date: LocalDate, val pct: Double)

/** Days under 100 % of [daily], most recent first; days without a measure or an unreadable date are left out. */
fun daysWithOutage(daily: List<DayPoint>): List<DayEntry> =
    daily.mapNotNull { p ->
        val pct = p.availabilityPct ?: return@mapNotNull null
        val date = runCatching { LocalDate.parse(p.date) }.getOrNull() ?: return@mapNotNull null
        if (pct < 100.0) DayEntry(date, pct) else null
    }.sortedByDescending { it.date }

/** "5 déc. · 98,6 %". */
fun dayEntryText(e: DayEntry): String = "${formatShortDate(e.date)} · ${formatPct(e.pct)}"

/** Outages that overlap [date] (local day in [zone]), in their given order; an ongoing outage runs until [now]. */
fun outagesOnDay(outages: List<Outage>, date: LocalDate, zone: ZoneId, now: Instant): List<Outage> {
    val dayStart = date.atStartOfDay(zone).toInstant()
    val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant()
    return outages.filter { o ->
        val start = parseInstantOrNull(o.startedAt) ?: return@filter false
        val end = o.endedAt?.let(::parseInstantOrNull) ?: now
        start < dayEnd && end > dayStart
    }
}

/**
 * Bottom sheet of a day strip: the days under 100 %, most recent first, or "Aucun jour avec coupure".
 * With [outages] (Detail), each day lists its outages under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(
    title: String,
    daily: List<DayPoint>,
    onDismiss: () -> Unit,
    outages: List<Outage>? = null,
    zone: ZoneId = ZoneId.of("Europe/Paris"),
    now: Instant = Instant.now(),
) {
    val c = LocalAppColors.current
    val days = daysWithOutage(daily)
    val today = now.atZone(zone).toLocalDate()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        sheetMaxWidth = SHEET_MAX_WIDTH,
        containerColor = c.surface,
        contentColor = c.onSurface,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            Text(
                title,
                Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                style = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, color = c.onSurface),
            )
            if (days.isEmpty()) {
                ListRow(
                    stringResource(R.string.day_sheet_none),
                    horizontalPadding = 24.dp,
                    leading = { IconBadge(AppIcons.Check, tint = c.onOkContainer, background = c.okContainer) },
                )
            }
            days.forEach { day ->
                ListRow(
                    dayEntryText(day),
                    horizontalPadding = 24.dp,
                    leading = { IconBadge(AppIcons.Warning, tint = c.onErrorContainer, background = c.errorContainer) },
                )
                outages?.let { outagesOnDay(it, day.date, zone, now) }?.forEach { o ->
                    Text(
                        outageTitle(o.startedAt, o.endedAt, zone, today),
                        Modifier.padding(start = 80.dp, end = 24.dp, bottom = 8.dp),
                        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant),
                    )
                }
            }
        }
    }
}
