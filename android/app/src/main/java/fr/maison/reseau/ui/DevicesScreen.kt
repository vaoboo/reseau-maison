package fr.maison.reseau.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.MainUiState
import fr.maison.reseau.MainViewModel
import fr.maison.reseau.R

/** "Appareils suivis": grouped list of the HA and Meross components, opened from the "Appareils" row. */
@Composable
fun DevicesScreen(viewModel: MainViewModel, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var unavailableOnly by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.refresh() }
    val statuses = when (state) {
        is MainUiState.Data -> (state as MainUiState.Data).status
        is MainUiState.Unreachable -> (state as MainUiState.Unreachable).lastKnown
        else -> null
    }
    val groups = followedDeviceGroups(statuses, unavailableOnly).map { group ->
        group.copy(rows = group.rows.filter { it.displayName.contains(query.trim(), ignoreCase = true) })
    }.filter { it.rows.isNotEmpty() }
    val total = followedDeviceGroups(statuses).sumOf { it.rows.size }

    Column(Modifier.fillMaxSize().background(LocalAppColors.current.background).statusBarsPadding()) {
        TopBar(stringResource(R.string.devices_title), onBack = onBack)
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.devices_search, total), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(AppIcons.Search, null, Modifier.size(20.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(AppIcons.Close, stringResource(R.string.devices_clear_search))
                }
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(stringResource(R.string.devices_all), !unavailableOnly, onClick = { unavailableOnly = false })
            FilterChip(
                stringResource(R.string.devices_unavailable, followedDeviceGroups(statuses, true).sumOf { it.rows.size }),
                unavailableOnly,
                onClick = { unavailableOnly = true },
            )
        }
        when {
            state is MainUiState.Loading && statuses == null -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            state is MainUiState.Unauthorized -> ScreenMessage(stringResource(R.string.main_unauthorized), onOpenSettings)
            groups.isEmpty() -> ScreenMessage(
                if (total == 0) stringResource(R.string.devices_empty) else stringResource(R.string.devices_empty_filter),
                null,
            )
            else -> LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 16.dp)) {
                groups.forEach { group ->
                    item(key = "header:${group.kind}") {
                        val label = when (group.kind) {
                            DeviceKind.HomeAssistant -> stringResource(R.string.devices_group_ha, group.rows.size)
                            DeviceKind.Meross -> stringResource(R.string.devices_group_meross, group.rows.size)
                        }
                        Text(
                            label,
                            Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(40.dp),
                            style = androidx.compose.ui.text.TextStyle(
                                fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                                color = LocalAppColors.current.onSurfaceVariant,
                            ),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    items(group.rows, key = { it.component.id }) { row ->
                        DeviceRow(row.component, row.displayName)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(c: ComponentStatus, name: String) {
    val level = if (c.ok) StatusLevel.Ok else StatusLevel.Error
    ListRow(
        name,
        subtitle = c.detail?.takeIf { it.isNotBlank() } ?: stringResource(R.string.chip_online),
        titleMaxLines = 2,
        subtitleMaxLines = 2,
        leading = { IconBadge(if (c.id.startsWith("meross:")) AppIcons.Devices else AppIcons.Home) },
        trailing = { StatusChip(level, stringResource(if (c.ok) R.string.chip_online else R.string.chip_offline), compact = true) },
    )
}

@Composable
private fun ScreenMessage(message: String, onRetry: (() -> Unit)?) {
    Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Text(message, color = LocalAppColors.current.onSurface, fontSize = 18.sp)
        if (onRetry != null) {
            androidx.compose.material3.Button(onClick = onRetry, Modifier.padding(top = 16.dp)) {
                Text(stringResource(R.string.stats_retry))
            }
        }
    }
}
