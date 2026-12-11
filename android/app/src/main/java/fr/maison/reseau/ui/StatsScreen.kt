package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.BoxStats
import fr.maison.reseau.ComponentStats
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
    onSeeAllUnavailable: () -> Unit = {},
    offer: FreeboxOffer = FreeboxOffer.None,
    scrollState: ScrollState = rememberScrollState(),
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
                SegmentedSelector(
                    Thresholds.PERIODS.map { stringResource(R.string.stats_period_days, it) },
                    Thresholds.PERIODS.indexOf(selectedPeriod),
                    { onSelectPeriod(Thresholds.PERIODS[it]) },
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
                                // Agent unreachable: the last data stay readable, dimmed, under a retry strip.
                                StaleStrip(last.components.generatedAt) { onRefresh() }
                                Column(Modifier.alpha(0.6f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    StatsContent(last, onOpenEntity, onSeeAllUnavailable, offer)
                                }
                            }
                        }
                        is StatsUiState.Data -> StatsContent(state, onOpenEntity, onSeeAllUnavailable, offer)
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
    onSeeAll: () -> Unit,
    offer: FreeboxOffer,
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
    // V3.3: in Expanded (tablet in landscape), "Trafic descendant" on the left, availability and "À surveiller"
    // on the right, with a taller chart; elsewhere the cards follow each other as in V3.2.
    if (LocalAppLayout.current == AppLayout.Expanded) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) { SpeedCard(data.box, data.period, end, coverage, offer, chartHeight = 160.dp) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AvailabilityCard(data, end, measured, partial)
                if (data.watch.isNotEmpty()) WatchCard(data.watch, data.period, onOpenEntity, onSeeAll)
            }
        }
        return
    }
    SpeedCard(data.box, data.period, end, coverage, offer)
    AvailabilityCard(data, end, measured, partial)
    if (data.watch.isNotEmpty()) WatchCard(data.watch, data.period, onOpenEntity, onSeeAll)
}

/** "Disponibilité, jour par jour": one strip of days per component, [measured] days per component id. */
@Composable
private fun AvailabilityCard(data: StatsUiState.Data, end: LocalDate, measured: Map<String, Int>, partial: Boolean) {
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CardTitle(stringResource(R.string.stats_availability_title))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.components.components.forEach {
                    ComponentStrip(it, data.period, end, if (partial) measured.getValue(it.id) else data.period)
                }
            }
            DayStripLegend()
        }
    }
}

/** "À surveiller": the least available entities of the period with at least one outage; a row opens the Detail. */
@Composable
private fun WatchCard(watch: List<EntityStats>, days: Int, onOpenEntity: (String) -> Unit, onSeeAll: () -> Unit) {
    val c = LocalAppColors.current
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(top = 16.dp, bottom = 4.dp)) {
            Text(
                stringResource(R.string.stats_watch_title, days),
                Modifier.padding(horizontal = 20.dp).padding(bottom = 4.dp),
                style = style(14, 20, FontWeight.Medium, c.onSurfaceVariant),
            )
            watch.forEach { e ->
                ListRow(
                    e.friendlyName ?: e.entityId,
                    height = 64.dp,
                    horizontalPadding = 20.dp,
                    subtitle = outageNote(e.outageCount, e.longestOutageS),
                    // V3.2-19 (G7): "N coupures · la plus longue : X" may wrap rather than be cut.
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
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
                Text(stringResource(R.string.stats_watch_all), style = style(14, 20, FontWeight.Medium, c.primary))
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
    chartHeight: Dp = 96.dp,
) {
    val c = LocalAppColors.current
    val summary = box.speeds.summary?.rateDown
    val values = ChartGeometry.dailyAverages(box.speeds.daily, days, end)
    val top = ChartGeometry.axisTop(values.filterNotNull().maxOrNull())
    AppCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                CardTitle(stringResource(R.string.stats_speed_title))
                box.availability?.availabilityPct?.let {
                    Box(
                        Modifier.height(28.dp).clip(RoundedCornerShape(8.dp)).background(c.primaryContainer).padding(horizontal = 10.dp),
                        Alignment.Center,
                    ) {
                        Text(
                            stringResource(R.string.stats_pill_available, formatPct(it)),
                            style = style(12, 16, FontWeight.Medium, c.onPrimaryContainer),
                        )
                    }
                }
            }
            coverage?.let {
                Text(it, Modifier.fillMaxWidth(), style = style(12, 16, color = c.onSurfaceVariant), textAlign = TextAlign.End)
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
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Figure(stringResource(R.string.stats_average), formatMbps(summary?.avg), Modifier.weight(1f))
                Figure(stringResource(R.string.stats_minimum), formatMbps(summary?.min), Modifier.weight(1f))
                Figure(stringResource(R.string.stats_maximum), formatMbps(summary?.max), Modifier.weight(1f))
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
private fun Figure(label: String, value: String, modifier: Modifier) {
    val c = LocalAppColors.current
    Column(modifier) {
        Text(label, style = style(12, 16, color = c.onSurfaceVariant))
        Text(value, style = style(18, 24, color = c.onSurface))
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
