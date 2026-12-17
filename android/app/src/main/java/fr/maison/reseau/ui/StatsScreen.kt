package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.BoxStats
import fr.maison.reseau.ComponentStats
import fr.maison.reseau.ComponentsStats
import fr.maison.reseau.DayPoint
import fr.maison.reseau.Range
import fr.maison.reseau.SpeedDay
import fr.maison.reseau.SpeedSummary
import fr.maison.reseau.Speeds
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.EntityStats
import fr.maison.reseau.FreeboxOffer
import fr.maison.reseau.offerComparison
import fr.maison.reseau.R
import fr.maison.reseau.StatsUiState
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private fun style(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, color: Color) =
    TextStyle(fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, color = color)

/** Statistics tab. [onRefresh] (retry, pull-to-refresh) returns the load so the pull indicator can follow it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    state: StatsUiState,
    selectedPeriod: Int,
    onSelectPeriod: (Int) -> Unit,
    onRefresh: () -> Job,
    onOpenSettings: () -> Unit,
    onOpenEntity: (String) -> Unit = {},
    onSeeWatchAll: () -> Unit = {},
    offer: FreeboxOffer = FreeboxOffer.None,
    scrollState: ScrollState = rememberScrollState(),
    followedDeviceIds: Set<String>? = null,
) {
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(c.background).statusBarsPadding()) {
        TopBar(stringResource(R.string.tab_stats))
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; onRefresh().join(); refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(horizontal = 16.dp, vertical = 0.dp)) {
                // VAO-20: in Expanded the selector is bounded to 320 dp, left-aligned; unchanged elsewhere.
                SegmentedSelector(
                    Thresholds.PERIODS.map { stringResource(R.string.stats_period_days, it) },
                    Thresholds.PERIODS.indexOf(selectedPeriod),
                    { onSelectPeriod(Thresholds.PERIODS[it]) },
                    modifier = if (LocalAppLayout.current == AppLayout.Expanded) {
                        Modifier.widthIn(max = 320.dp)
                    } else {
                        Modifier
                    },
                )
                // The new period is loading: the old cards stay, a thin bar says so.
                if (state is StatsUiState.Data && state.period != selectedPeriod) {
                    LinearProgressIndicator(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        color = c.primary,
                        trackColor = c.primaryContainer,
                    )
                }
                Column(Modifier.padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (state) {
                        StatsUiState.Loading -> {
                            LoadingCard(stringResource(R.string.stats_speed_title))
                            LoadingCard(stringResource(R.string.stats_availability_title))
                        }
                        StatsUiState.Unavailable -> Message(stringResource(R.string.stats_agent_outdated))
                        StatsUiState.Unauthorized -> {
                            Message(stringResource(R.string.main_unauthorized), c.error)
                            Button(onClick = onOpenSettings) { Text(stringResource(R.string.stats_unauthorized_settings)) }
                        }
                        is StatsUiState.Unreachable -> {
                            val last = state.lastKnown
                            if (last == null) {
                                Message(stringResource(R.string.stats_load_error))
                                Button(onClick = { onRefresh() }) { Text(stringResource(R.string.stats_retry)) }
                            } else {
                                // Agent unreachable: the last data stay readable under a retry strip. V3.5 (VAO-17): no
                                // dimming of the texts any more; each card says « périmé », only the curve is dimmed.
                                StaleStrip(last.components.generatedAt) { onRefresh() }
                                StatsContent(last, onOpenEntity, onSeeWatchAll, offer, staleCardLook(stale = true), followedDeviceIds = followedDeviceIds)
                            }
                        }
                        is StatsUiState.Data -> StatsContent(state, onOpenEntity, onSeeWatchAll, offer, followedDeviceIds = followedDeviceIds)
                    }
                }
            }
        }
    }
}

@Composable
private fun StaleStrip(generatedAt: String, onRetry: () -> Unit) {
    val c = LocalAppColors.current
    val zone = ZoneId.of("Europe/Paris")
    val at = formatSince(generatedAt, zone, LocalDate.now(zone))
    AppCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.stats_stale_data, at), Modifier.weight(1f), style = style(14, 20, color = c.onSurface))
            TextButton(onClick = onRetry) { Text(stringResource(R.string.stats_retry)) }
        }
    }
}

@Composable
private fun Message(text: String, color: Color = LocalAppColors.current.onSurface) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 12.dp), style = style(16, 24, color = color))
}

@Composable
private fun CardTitle(text: String) {
    Text(text, style = style(14, 20, FontWeight.Medium, LocalAppColors.current.onSurfaceVariant))
}

/** Rounded pill of a card header (« 99,8 % disponible », « périmé »): 28 dp high, radius 8, text 12/16 Medium. */
@Composable
private fun HeaderPill(text: String, textColor: Color, background: Color) {
    Box(
        Modifier.height(28.dp).clip(RoundedCornerShape(8.dp)).background(background).padding(horizontal = 10.dp),
        Alignment.Center,
    ) {
        Text(text, style = style(12, 16, FontWeight.Medium, textColor), maxLines = 1, softWrap = false)
    }
}

/**
 * Header of a Statistics card: the [title], the « périmé » pill when [look] says so (V3.5, VAO-17), then [trailing]
 * pushed to the right. When the line is too narrow (font scale 1.3), the pills go to the next line instead of
 * cutting a text (R1, R2). Fresh data: same rendering as the V3.4 row.
 */
@Composable
private fun CardHeader(
    title: String,
    look: StaleCardLook,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val c = LocalAppColors.current
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        CardTitle(title)
        if (look.showStalePill) {
            val (text, background) = stalePillColors(c)
            HeaderPill(stringResource(R.string.stats_stale_pill), text, background)
        }
        if (trailing != null) {
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

@Composable
private fun LoadingCard(title: String) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardTitle(title)
            Box(Modifier.fillMaxWidth().height(96.dp), Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun StatsContent(
    data: StatsUiState.Data,
    onOpenEntity: (String) -> Unit,
    onSeeWatchAll: () -> Unit,
    offer: FreeboxOffer,
    look: StaleCardLook = staleCardLook(stale = false),
    followedDeviceIds: Set<String>? = null,
) {
    val empty = data.components.components.all { it.availabilityPct == null } && data.box.speeds.daily.isEmpty()
    if (empty) {
        Message(stringResource(R.string.stats_empty))
        return
    }
    val end = ChartGeometry.parisDate(data.components.generatedAt) ?: LocalDate.now()
    // V3.2-18: the coverage counts the measured bars of the strips (the best-measured component), and with a
    // partial coverage each downtime is reported over that component's measured days.
    val measured = data.components.components.associate { it.id to ChartGeometry.measuredDays(it.daily, data.period, end) }
    val partial = coverageNote(data.components.observedPct, data.period) != null
    val coverage = coverageNote(data.components.observedPct, data.period, measured.values.maxOrNull())
    val watchTotal = data.watchTotal
    // V3.3: in Expanded (tablet in landscape), "Trafic descendant" on the left, availability and "À surveiller"
    // on the right, with a taller chart; elsewhere the cards follow each other as in V3.2.
    if (LocalAppLayout.current == AppLayout.Expanded) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) { SpeedCard(data.box, data.period, end, coverage, offer, look, chartHeight = 160.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AvailabilityCard(data, end, measured, partial, look, followedDeviceIds)
                if (data.watch.isNotEmpty()) WatchCard(data.watch, watchTotal, data.period, onOpenEntity, onSeeWatchAll, look)
            }
        }
        return
    }
    SpeedCard(data.box, data.period, end, coverage, offer, look)
    AvailabilityCard(data, end, measured, partial, look, followedDeviceIds)
    if (data.watch.isNotEmpty()) WatchCard(data.watch, watchTotal, data.period, onOpenEntity, onSeeWatchAll, look)
}

/** "Disponibilité, jour par jour": one strip of days per component, [measured] days per component id. */
@Composable
private fun AvailabilityCard(
    data: StatsUiState.Data,
    end: LocalDate,
    measured: Map<String, Int>,
    partial: Boolean,
    look: StaleCardLook,
    followedDeviceIds: Set<String>? = null,
) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardHeader(stringResource(R.string.stats_availability_title), look)
            val groups = groupStatsComponents(data.components.components).let { g ->
                // VAO-76 : le groupe Appareils suit la sélection de suivi de cet appareil.
                if (followedDeviceIds == null) g else g.copy(devices = filterStatsDevices(g.devices, followedDeviceIds))
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                groups.infrastructure.forEach {
                    ComponentStrip(it, data.period, end, if (partial) measured.getValue(it.id) else data.period)
                }
                if (groups.devices.isNotEmpty()) {
                    var expanded by rememberSaveable { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clickable { expanded = !expanded },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            devicesGroupLabel(groups.devices.size, devicesGroupPct(groups.devices), stringResource(R.string.stats_devices_group)),
                            Modifier.weight(1f),
                            style = style(14, 20, FontWeight.Medium, LocalAppColors.current.onSurfaceVariant),
                            maxLines = 1,
                        )
                        Icon(
                            AppIcons.ExpandMore,
                            stringResource(R.string.stats_group_toggle),
                            Modifier.size(20.dp),
                            tint = LocalAppColors.current.onSurfaceVariant,
                        )
                    }
                    if (expanded) {
                        groups.devices.forEach {
                            ComponentStrip(it, data.period, end, if (partial) measured.getValue(it.id) else data.period)
                        }
                    }
                }
            }
            DayStripLegend()
        }
    }
}

/** "À surveiller": the least available entities of the period with at least one outage; a row opens the Detail. */
@Composable
private fun WatchCard(
    watch: List<EntityStats>,
    total: Int,
    days: Int,
    onOpenEntity: (String) -> Unit,
    onSeeAll: () -> Unit,
    look: StaleCardLook,
) {
    val c = LocalAppColors.current
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
            CardHeader(
                stringResource(R.string.stats_watch_title, days),
                look,
                Modifier.padding(horizontal = 20.dp).padding(bottom = 4.dp),
            )
            watch.forEach { e ->
                val row = watchRowModel(e)
                ListRow(
                    row.title,
                    height = 64.dp,
                    horizontalPadding = 20.dp,
                    subtitle = row.subtitle,
                    // V3.2-19 (G7) + VAO-65 (R1/R2): one-word name on one line cut in the middle,
                    // several-words name on two lines at most; the outage note is bonded so the
                    // longest-outage duration is never alone on the last line.
                    titleMaxLines = row.titleMaxLines,
                    titleMiddleEllipsis = row.titleMiddleEllipsis,
                    subtitleMaxLines = row.subtitleMaxLines,
                    leading = {
                        if (e.currentlyDown) IconBadge(AppIcons.Warning, tint = c.onErrorContainer, background = c.errorContainer)
                        else IconBadge(AppIcons.Warning, tint = c.onSurfaceVariant, background = c.neutralChip)
                    },
                    trailing = {
                        Text(formatPct(e.availabilityPct), style = style(14, 20, FontWeight.Medium, pctColor(e.availabilityPct)))
                    },
                    onClick = { onOpenEntity(e.entityId) },
                )
            }
            Box(
                Modifier.fillMaxWidth().height(48.dp).clickable(onClick = onSeeAll).padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(stringResource(R.string.stats_watch_all, total), style = style(14, 20, FontWeight.Medium, c.primary))
            }
        }
    }
}

@Composable
private fun SpeedCard(
    box: BoxStats,
    days: Int,
    end: LocalDate,
    coverage: String?,
    offer: FreeboxOffer,
    look: StaleCardLook,
    chartHeight: Dp = 96.dp,
) {
    val c = LocalAppColors.current
    val summary = box.speeds.summary?.rateDown
    val values = ChartGeometry.dailyAverages(box.speeds.daily, days, end)
    val top = ChartGeometry.axisTop(values.filterNotNull().maxOrNull())
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val availablePct = box.availability?.availabilityPct
            CardHeader(
                stringResource(R.string.stats_speed_title),
                look,
                trailing = availablePct?.let {
                    { HeaderPill(stringResource(R.string.stats_pill_available, formatPct(it)), c.onPrimaryContainer, c.primaryContainer) }
                },
            )
            coverage?.let {
                Text(it, Modifier.fillMaxWidth(), style = style(12, 16, color = c.onSurfaceVariant), textAlign = TextAlign.End)
            }
            // VAO-23: mean and maximum of the drawn points, so the curve and the figures below are linked.
            dailyPointsSummary(values.filterNotNull())?.let {
                Text(
                    stringResource(R.string.stats_drawn_points, formatMbps(it.mean), formatMbps(it.max)),
                    Modifier.fillMaxWidth(),
                    style = style(12, 16, color = c.onSurfaceVariant),
                )
            }
            // V3.2-18 (G3): with too few measured days the curve would be a stub against the right edge,
            // so a message takes its place (the three figures stay).
            val measuredSpeedDays = values.count { it != null }
            val minDays = ChartGeometry.speedChartMinDays(days)
            if (measuredSpeedDays >= minDays) {
                SpeedChart(
                    values,
                    top,
                    formatMbps(top),
                    ChartGeometry.axisDates(end, days).map(::formatShortDate),
                    stringResource(R.string.stats_chart_description, days),
                    height = chartHeight,
                    curveAlpha = look.curveAlpha,
                )
            } else {
                Box(Modifier.fillMaxWidth().height(chartHeight).clip(RoundedCornerShape(12.dp)).background(c.neutralChip).padding(16.dp), Alignment.Center) {
                    Text(
                        stringResource(R.string.stats_chart_too_few, minDays, measuredSpeedDays),
                        style = style(14, 20, color = c.onSurfaceVariant),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            // VAO-23: the three figures below are raw samples (summary), not the daily points of the curve.
            Text(stringResource(R.string.stats_raw_measures), style = style(12, 16, FontWeight.Medium, c.onSurfaceVariant))
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure(stringResource(R.string.stats_average), formatMbps(summary?.avg), Modifier.weight(1f))
                Figure(stringResource(R.string.stats_minimum), formatMbps(summary?.min), Modifier.weight(1f))
                // VAO-23: the instantaneous peak carries its own stamp, short format of Format.kt.
                Figure(
                    stringResource(R.string.stats_maximum),
                    formatMbps(summary?.max),
                    Modifier.weight(1f),
                    note = peakAtLabel(box.speeds.summary?.maxAt, ZoneId.of("Europe/Paris"), end),
                )
            }
            val line = box.speeds.summary?.lineDown
            lineRateRange(line?.min, line?.max)?.let {
                Text(stringResource(R.string.stats_line_rate, it), style = style(14, 20, color = c.onSurface))
            }
            // Compared with the offer chosen in Settings; nothing when no offer is chosen or no line rate is known.
            offerComparison(line?.max, offer)?.let {
                Text(it, style = style(14, 20, color = c.onSurface))
                Text(stringResource(R.string.stats_offer_note), style = style(12, 16, color = c.onSurfaceVariant))
            }
        }
    }
}

@Composable
private fun Figure(label: String, value: String, modifier: Modifier, note: String? = null) {
    val c = LocalAppColors.current
    Column(modifier) {
        Text(label, style = style(12, 16, color = c.onSurfaceVariant))
        Text(value, style = style(18, 24, color = c.onSurface))
        note?.let { Text(it, style = style(12, 16, color = c.onSurfaceVariant)) }
    }
}

@Composable
private fun ComponentStrip(comp: ComponentStats, days: Int, end: LocalDate, measuredDays: Int) {
    val c = LocalAppColors.current
    val name = when (comp.id) {
        "freebox" -> stringResource(R.string.component_freebox)
        "home_assistant" -> stringResource(R.string.component_home_assistant)
        "tapo" -> stringResource(R.string.component_tapo)
        else -> comp.label.ifBlank { comp.id }
    }
    var sheet by rememberSaveable { mutableStateOf(false) }
    // The whole block opens the day sheet: a target taller than the 24 dp strip.
    Column(
        Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.day_strip_open)) { sheet = true },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = style(14, 20, color = c.onSurface))
            Column(horizontalAlignment = Alignment.End) {
                Text(formatPct(comp.availabilityPct), style = style(14, 20, FontWeight.Medium, pctColor(comp.availabilityPct)))
                Text(downtimeNote(comp.totalDowntimeS, days, measuredDays), style = style(12, 16, color = c.onSurfaceVariant))
            }
        }
        DayStrip(
            days,
            ChartGeometry.downDays(comp.daily, days, end),
            unknown = ChartGeometry.unknownDays(comp.daily, days, end),
        )
        Text(outageNote(comp.outageCount, comp.longestOutageS), style = style(12, 16, color = c.onSurfaceVariant))
    }
    if (sheet) DaySheet(name, comp.daily, onDismiss = { sheet = false })
}

// V3.5 (VAO-17, R5): stale statistics (agent unreachable) at font scale 1.0 and 1.3, light and dark, on 360 dp.
private fun previewStaleData(): StatsUiState.Data {
    val end = LocalDate.of(2026, 12, 10)
    val days = 30
    val dates = List(days) { end.minusDays((days - 1 - it).toLong()).toString() }
    fun comp(id: String, pct: Double, outages: Int) = ComponentStats(
        id, availabilityPct = pct, outageCount = outages, totalDowntimeS = outages * 1800L, longestOutageS = 1800L,
        daily = dates.mapIndexed { i, d -> DayPoint(d, if (i == 12 && outages > 0) 97.9 else 100.0) },
    )
    return StatsUiState.Data(
        period = days,
        components = ComponentsStats(
            "2026-12-10T13:02:00Z", days,
            components = listOf(comp("freebox", 99.8, 1), comp("home_assistant", 100.0, 0), comp("tapo", 96.5, 3)),
        ),
        box = BoxStats(
            days,
            availability = ComponentStats("freebox", availabilityPct = 99.8),
            speeds = Speeds(
                SpeedSummary(rateDown = Range(41.0, 2.0, 612.0), lineDown = Range(940.0, 940.0, 1000.0), maxAt = "2026-12-10T12:30:00Z"),
                dates.mapIndexed { i, d -> SpeedDay(d, rateDown = Range(avg = 30.0 + (i % 7) * 4.0)) },
            ),
        ),
        watch = listOf(EntityStats("light.salon", "Lampe du salon", "light", 92.4, 6, 7200L, currentlyDown = true)),
    )
}

@Composable
private fun StaleStatsPreviewContent() {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) {
            Column(
                Modifier.background(LocalAppColors.current.background).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val data = previewStaleData()
                StaleStrip(data.components.generatedAt) {}
                StatsContent(data, {}, {}, FreeboxOffer.None, staleCardLook(stale = true))
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 2200)
@Composable
private fun StaleStatsPreview() = StaleStatsPreviewContent()

@Preview(showBackground = true, widthDp = 360, heightDp = 2400, fontScale = 1.3f)
@Composable
private fun StaleStatsLargeFontPreview() = StaleStatsPreviewContent()
