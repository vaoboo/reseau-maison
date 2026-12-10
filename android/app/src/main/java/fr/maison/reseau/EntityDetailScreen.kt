package fr.maison.reseau

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.charts.ChartGeometry
import fr.maison.reseau.charts.DailyStrip
import fr.maison.reseau.ui.AppIcons
import fr.maison.reseau.ui.StatusColors
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.color
import fr.maison.reseau.ui.containerColor
import fr.maison.reseau.ui.formatDuration
import fr.maison.reseau.ui.formatPct
import fr.maison.reseau.ui.formatSince
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateTimeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())

private fun formatLastChanged(s: String): String =
    parseInstantOrNull(s)?.let { dateTimeFormat.format(it) } ?: s

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityDetailScreen(viewModel: EntityDetailViewModel, onBack: () -> Unit) {
    val ui by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    val entity = ui.entity
    val attrs = attributePairs(entity.attributes)
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val down = entity.state == "unavailable" || entity.state == "unknown"
    val level = if (down) Thresholds.Level.Bad else Thresholds.Level.Good
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(displayName(entity)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.Back, stringResource(R.string.main_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(
                    Modifier.fillMaxWidth()
                        .background(level.containerColor(), RoundedCornerShape(28.dp))
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (down) {
                        Text("Indisponible", style = MaterialTheme.typography.headlineMedium, color = StatusColors.Bad)
                        Text(
                            stringResource(
                                R.string.entity_down_since,
                                formatSince(entity.lastChanged, zone, today),
                            ),
                            color = StatusColors.Bad,
                        )
                    } else {
                        Text(displayState(entity), style = MaterialTheme.typography.headlineMedium)
                    }
                    Text(entity.entityId, style = MaterialTheme.typography.labelLarge)
                }
            }
            when (val st = ui.stats) {
                StatsPart.Loading -> item { Text(stringResource(R.string.main_loading)) }
                StatsPart.Absent -> {}
                is StatsPart.Data -> {
                    item { AvailabilityCard(st) }
                    item { OutagesCard(st, zone, today) }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text(
                            stringResource(R.string.entity_attributes),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Field(stringResource(R.string.entity_name), displayName(entity))
                        Field(stringResource(R.string.entity_id), entity.entityId)
                        Field(stringResource(R.string.entity_state), displayState(entity))
                        Field(stringResource(R.string.entity_last_changed), formatLastChanged(entity.lastChanged))
                        if (attrs.isEmpty()) Text(stringResource(R.string.entity_no_attributes))
                        attrs.forEach { (k, v) -> Field(k, v) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvailabilityCard(st: StatsPart.Data) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.entity_availability_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    formatPct(st.availabilityPct),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Thresholds.level(st.availabilityPct).color(),
                )
                Text(
                    stringResource(
                        R.string.entity_availability_summary,
                        pluralStringResource(R.plurals.entity_outage_count, st.outageCount, st.outageCount),
                        formatDuration(st.totalDowntimeS),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            DailyStrip(
                ChartGeometry.stripCells(st.daily, Thresholds.DEFAULT_PERIOD),
                stringResource(R.string.entity_strip_description),
            )
        }
    }
}

@Composable
private fun OutagesCard(st: StatsPart.Data, zone: ZoneId, today: LocalDate) {
    if (st.outages.isEmpty()) return
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.entity_outages_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            st.outages.forEach { item ->
                val o = item.outage
                val start = formatSince(o.startedAt, zone, today)
                Column {
                    if (item.ongoing) {
                        Text(stringResource(R.string.entity_outage_since, start))
                        Text(
                            stringResource(R.string.entity_outage_ongoing, formatDuration(item.durationS)),
                            color = StatusColors.Bad,
                        )
                    } else {
                        Text(
                            stringResource(
                                R.string.entity_outage_range,
                                start,
                                o.endedAt?.let { formatSince(it, zone, today) } ?: "—",
                            ),
                        )
                        Text(
                            listOfNotNull(formatDuration(item.durationS), endReasonText(o.endReason))
                                .joinToString(" · "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column(Modifier.padding(vertical = 4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
