package fr.maison.reseau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import fr.maison.reseau.ui.AppIcons
import fr.maison.reseau.ui.StatusColors
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.color
import fr.maison.reseau.ui.formatDuration
import fr.maison.reseau.ui.formatPct
import java.time.Instant
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntityListScreen(
    viewModel: EntityListViewModel,
    opening: Int,
    onBack: () -> Unit,
    onOpenEntity: (Entity) -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, opening) { viewModel.loadForOpening(opening) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.entities_title)) },
                navigationIcon = { TextButton(onClick = onBack) { Text(stringResource(R.string.main_back)) } },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                EntityListState.Loading -> Text(stringResource(R.string.main_loading), Modifier.padding(16.dp))
                EntityListState.Unauthorized -> {
                    Text(
                        stringResource(R.string.main_unauthorized),
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                    TextButton(onClick = { viewModel.retry() }) { Text(stringResource(R.string.entities_retry)) }
                }
                EntityListState.HaUnavailable -> {
                    Text(
                        stringResource(R.string.main_ha_unavailable),
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    TextButton(onClick = { viewModel.retry() }) { Text(stringResource(R.string.entities_retry)) }
                }
                EntityListState.Unreachable -> {
                    Text(
                        stringResource(R.string.main_banner_unreachable),
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    TextButton(onClick = { viewModel.retry() }) { Text(stringResource(R.string.entities_retry)) }
                }
                is EntityListState.Data -> DataContent(s.rows, query, filter, viewModel, onOpenEntity)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DataContent(
    rows: List<EntityRow>,
    query: String,
    filter: EntityFilter,
    viewModel: EntityListViewModel,
    onOpenEntity: (Entity) -> Unit,
) {
    OutlinedTextField(
        value = query,
        onValueChange = viewModel::setQuery,
        placeholder = { Text(stringResource(R.string.entities_search, rows.size)) },
        leadingIcon = { Icon(AppIcons.Search, null) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = filter == EntityFilter.All,
            onClick = { viewModel.setFilter(EntityFilter.All) },
            label = { Text(stringResource(R.string.entities_chip_all)) },
        )
        FilterChip(
            selected = filter == EntityFilter.Unavailable,
            onClick = { viewModel.setFilter(EntityFilter.Unavailable) },
            label = { Text(stringResource(R.string.entities_chip_unavailable, unavailableCount(rows))) },
        )
        domainChips(rows).forEach { chip ->
            FilterChip(
                selected = filter == EntityFilter.Domain(chip.domain),
                onClick = { viewModel.setFilter(EntityFilter.Domain(chip.domain)) },
                label = { Text(chip.label) },
            )
        }
    }
    val groups = groupRowsByDomain(filterRows(rows, filter, query))
    if (groups.isEmpty()) {
        Text(stringResource(R.string.entities_empty), Modifier.padding(16.dp))
        return
    }
    val now = Instant.now()
    LazyColumn(Modifier.fillMaxSize()) {
        groups.forEach { (domain, list) ->
            item(key = "domain:$domain") {
                Text(
                    stringResource(R.string.entities_group_header, domainLabel(domain), list.size),
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(list, key = { it.entity.entityId }) { r ->
                val down = isUnavailable(r)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenEntity(r.entity) }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(displayName(r.entity), style = MaterialTheme.typography.titleMedium)
                        Text(
                            rowStateText(r, now) { formatDuration(it) },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (down) StatusColors.Bad else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (r.availabilityPct != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                formatPct(r.availabilityPct),
                                style = MaterialTheme.typography.labelLarge,
                                color = Thresholds.level(r.availabilityPct).color(),
                            )
                            Text(
                                stringResource(R.string.entities_availability_period),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                }
            }
        }
    }
}
