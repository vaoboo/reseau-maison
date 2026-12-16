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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.maison.reseau.AgentApi
import fr.maison.reseau.ApiResult
import fr.maison.reseau.NetworkDevice
import fr.maison.reseau.NetworkFilter
import fr.maison.reseau.NetworkResponse
import fr.maison.reseau.R
import fr.maison.reseau.networkDisplayName
import fr.maison.reseau.onlineNetworkCounts
import fr.maison.reseau.onlineNetworkDevices
import fr.maison.reseau.sortNetworkDevices

private sealed interface NetworkUiState {
    data object Loading : NetworkUiState
    data class Data(val response: NetworkResponse) : NetworkUiState
    data object Error : NetworkUiState
}

/** Network inventory: a separate screen, never a fourth/fifth tab. No address is ever displayed. */
@Composable
fun NetworkScreen(api: AgentApi, onBack: () -> Unit, onOpenSettings: () -> Unit) {
    var state by remember { mutableStateOf<NetworkUiState>(NetworkUiState.Loading) }
    var filter by remember { mutableStateOf(NetworkFilter.All) }
    var attempt by remember { mutableStateOf(0) }
    LaunchedEffect(api, attempt) {
        state = when (val r = api.network()) {
            is ApiResult.Ok -> NetworkUiState.Data(r.value)
            ApiResult.Unauthorized -> {
                onOpenSettings()
                NetworkUiState.Error
            }
            else -> NetworkUiState.Error
        }
    }
    Column(Modifier.fillMaxSize().background(LocalAppColors.current.background).statusBarsPadding()) {
        TopBar(stringResource(R.string.network_title), onBack = onBack)
        when (val s = state) {
            NetworkUiState.Loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            NetworkUiState.Error -> Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                Text(stringResource(R.string.network_error), color = LocalAppColors.current.error, fontSize = 18.sp)
                Button(onClick = { attempt++ }, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.stats_retry)) }
            }
            is NetworkUiState.Data -> NetworkData(s.response, filter, { filter = it }) { attempt++ }
        }
    }
}

@Composable
private fun NetworkData(
    response: NetworkResponse,
    filter: NetworkFilter,
    onFilter: (NetworkFilter) -> Unit,
    onRetry: () -> Unit,
) {
    if (!response.available) {
        Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text(response.error ?: stringResource(R.string.network_error), color = LocalAppColors.current.error, fontSize = 18.sp)
            Button(onClick = onRetry, Modifier.padding(top = 16.dp)) { Text(stringResource(R.string.stats_retry)) }
        }
        return
    }
    val online = onlineNetworkDevices(response.devices)
    val c = onlineNetworkCounts(online)
    Text(
        stringResource(R.string.network_summary, c.total, c.wired, c.wifi),
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        color = LocalAppColors.current.onSurfaceVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(stringResource(R.string.network_filter_all), filter == NetworkFilter.All, onClick = { onFilter(NetworkFilter.All) })
        FilterChip(stringResource(R.string.network_filter_new), filter == NetworkFilter.New, onClick = { onFilter(NetworkFilter.New) })
        FilterChip(stringResource(R.string.network_filter_wired), filter == NetworkFilter.Wired, onClick = { onFilter(NetworkFilter.Wired) })
        FilterChip(stringResource(R.string.network_filter_wifi), filter == NetworkFilter.Wifi, onClick = { onFilter(NetworkFilter.Wifi) })
    }
    val devices = sortNetworkDevices(online, filter)
    if (devices.isEmpty()) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Text(stringResource(R.string.network_empty), color = LocalAppColors.current.onSurfaceVariant, fontSize = 16.sp)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp, bottom = 16.dp)) {
        items(devices.size) { index -> NetworkRow(devices[index]) }
    }
}

@Composable
private fun NetworkRow(device: NetworkDevice) {
    // NetworkData only passes online devices (VAO-69); the offline branches stay defensive.
    val level = when {
        device.isNew -> StatusLevel.Unknown
        device.online -> StatusLevel.Ok
        else -> StatusLevel.Error
    }
    val pill = when {
        device.isNew -> stringResource(R.string.network_new_pill)
        device.online -> stringResource(R.string.chip_online)
        else -> stringResource(R.string.chip_offline)
    }
    val subtitle = device.availability60?.let { stringResource(R.string.network_availability, it) }
    ListRow(
        networkDisplayName(device, stringResource(R.string.network_unknown)),
        subtitle = subtitle,
        titleMaxLines = 2,
        subtitleMaxLines = 1,
        leading = { IconBadge(AppIcons.Router) },
        trailing = { StatusChip(level, pill, compact = true) },
    )
}
