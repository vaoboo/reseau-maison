package fr.maison.reseau

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.maison.reseau.charts.ChartGeometry
import fr.maison.reseau.charts.DailyStrip
import fr.maison.reseau.charts.SpeedChart
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.color
import fr.maison.reseau.ui.containerColor
import fr.maison.reseau.ui.formatDuration
import fr.maison.reseau.ui.formatPct
import fr.maison.reseau.ui.onContainerColor
import java.time.LocalDate

@Composable
fun StatsScreen(
    state: StatsUiState,
    selectedPeriod: Int,
    onSelectPeriod: (Int) -> Unit,
    onRetry: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tab_stats), style = MaterialTheme.typography.headlineMedium)
        PeriodSelector(selectedPeriod, onSelectPeriod)
        when (state) {
            StatsUiState.Loading -> Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() }
            StatsUiState.Unavailable -> Text(stringResource(R.string.stats_agent_outdated))
            StatsUiState.Unauthorized -> {
                Text(stringResource(R.string.main_unauthorized), color = MaterialTheme.colorScheme.error)
                Button(onClick = onOpenSettings) { Text(stringResource(R.string.stats_unauthorized_settings)) }
            }
            is StatsUiState.Data -> StatsContent(state)
            is StatsUiState.Unreachable -> {
                val level = Thresholds.Level.Unknown
                Text(
                    stringResource(R.string.stats_unreachable),
                    Modifier.fillMaxWidth().background(level.containerColor(), RoundedCornerShape(12.dp)).padding(12.dp),
                    color = onContainerColor(),
                )
                Button(onClick = onRetry) { Text(stringResource(R.string.stats_retry)) }
                state.lastKnown?.let { StatsContent(it) }
            }
        }
    }
}

@Composable
private fun PeriodSelector(selected: Int, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Thresholds.PERIODS.forEachIndexed { i, days ->
            SegmentedButton(
                selected = days == selected,
                onClick = { onSelect(days) },
                shape = SegmentedButtonDefaults.itemShape(i, Thresholds.PERIODS.size),
            ) { Text(stringResource(R.string.stats_period_days, days)) }
        }
    }
}

@Composable
private fun StatsContent(data: StatsUiState.Data) {
    val empty = data.components.components.all { it.availabilityPct == null } &&
        data.box.speeds.daily.isEmpty()
    if (empty) {
        Text(stringResource(R.string.stats_empty))
        return
    }
    val observed = data.components.observedPct
    if (observed != null && observed < 100) {
        Text(
            stringResource(R.string.stats_observed, formatPct(observed)),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    SpeedCard(data.box)
    val end = ChartGeometry.parisDate(data.components.generatedAt)
    data.components.components.forEach { ComponentCard(it, data.period, end) }
}

@Composable
private fun SpeedCard(box: BoxStats) {
    val daily = box.speeds.daily
    val hasLine = daily.any { it.lineDown != null }
    var useLine by remember { mutableStateOf(false) }
    val line = useLine && hasLine
    val series = daily.map { if (line) it.lineDown else it.rateDown }
    val summary = if (line) box.speeds.summary?.lineDown else box.speeds.summary?.rateDown
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.stats_speed_title), style = MaterialTheme.typography.titleMedium)
            if (hasLine) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!line, { useLine = false }, { Text(stringResource(R.string.stats_speed_current)) })
                    FilterChip(line, { useLine = true }, { Text(stringResource(R.string.stats_speed_line)) })
                }
            }
            SpeedChart(series, summary, dayMonth(daily.firstOrNull()?.date), dayMonth(daily.lastOrNull()?.date))
        }
    }
}

@Composable
private fun ComponentCard(c: ComponentStats, days: Int, end: LocalDate?) {
    val res = LocalContext.current.resources
    val level = Thresholds.level(c.availabilityPct)
    val name = when (c.id) {
        "freebox" -> stringResource(R.string.component_freebox)
        "home_assistant" -> stringResource(R.string.component_home_assistant)
        "tapo" -> stringResource(R.string.component_tapo)
        else -> c.label.ifBlank { c.id }
    }
    val cells = ChartGeometry.stripCells(c.daily, days, end)
    val goodDays = cells.count { it == Thresholds.Level.Good }
    val outages = res.getQuantityString(R.plurals.stats_outage_count, c.outageCount, c.outageCount)
    val description = stringResource(
        R.string.stats_strip_description,
        res.getQuantityString(R.plurals.stats_days_without_outage, goodDays, goodDays),
        outages,
    )
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(formatPct(c.availabilityPct), style = MaterialTheme.typography.headlineMedium, color = level.color())
            Text(
                if (c.outageCount == 0) stringResource(R.string.stats_no_outage)
                else stringResource(R.string.stats_outages_line, outages, formatDuration(c.longestOutageS)),
                style = MaterialTheme.typography.bodyMedium,
            )
            DailyStrip(cells, description)
        }
    }
}

/** "2026-12-10" -> "10/12"; empty when absent or unparseable. */
private fun dayMonth(date: String?): String =
    runCatching { LocalDate.parse(date).let { "%02d/%02d".format(it.dayOfMonth, it.monthValue) } }.getOrDefault("")
