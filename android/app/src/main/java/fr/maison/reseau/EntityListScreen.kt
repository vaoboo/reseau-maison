package fr.maison.reseau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
                is EntityListState.Data -> {
                    OutlinedTextField(
                        value = query,
                        onValueChange = viewModel::setQuery,
                        label = { Text(stringResource(R.string.entities_search)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    val groups = groupByDomain(filterEntities(s.entities, query))
                    if (groups.isEmpty()) {
                        Text(stringResource(R.string.entities_empty), Modifier.padding(16.dp))
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            groups.forEach { (domain, list) ->
                                item(key = "domain:$domain") {
                                    Text(
                                        domain,
                                        Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                                items(list, key = { it.entityId }) { e ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenEntity(e) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(displayName(e), style = MaterialTheme.typography.titleMedium)
                                            Text(e.entityId, style = MaterialTheme.typography.bodySmall)
                                        }
                                        Text(displayState(e), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
