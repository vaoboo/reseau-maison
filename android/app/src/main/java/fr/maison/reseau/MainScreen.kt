package fr.maison.reseau

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private const val REFRESH_MS = 30_000L
private const val TICK_MS = 10_000L
private val GREEN = Color(0xFF2E7D32)
private val RED = Color(0xFFC62828)
private val GREY = Color(0xFF9E9E9E)
private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())

private fun formatTime(s: String): String =
    parseInstantOrNull(s)?.let { timeFormat.format(it) } ?: s

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    viewModel: MainViewModel,
    onOpenSettings: () -> Unit,
    onOpenEntities: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Auto refresh every 30 s, only while the screen is at least STARTED (visible).
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_MS)
            }
        }
    }

    // Ticker so staleness is recomputed as time passes, scoped to the visible lifecycle like the refresh loop.
    var now by remember { mutableStateOf(Instant.now(viewModel.clock)) }
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Instant.now(viewModel.clock)
                delay(TICK_MS)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.main_title)) },
                actions = {
                    TextButton(onClick = { viewModel.refresh() }) { Text(stringResource(R.string.main_refresh)) }
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.main_settings)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when (val s = state) {
                MainUiState.Loading -> Text(stringResource(R.string.main_loading), Modifier.padding(16.dp))
                MainUiState.Unauthorized ->
                    Text(
                        stringResource(R.string.main_unauthorized),
                        Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                is MainUiState.Data -> StatusList(s.status, now, forceGrey = false, onOpenEntities)
                is MainUiState.Unreachable -> {
                    Text(
                        stringResource(R.string.main_banner_unreachable),
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer).padding(12.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    s.lastKnown?.let { StatusList(it, now, forceGrey = true, onOpenEntities) }
                }
            }
        }
    }
}

@Composable
private fun StatusList(status: StatusResponse, now: Instant, forceGrey: Boolean, onOpenEntities: () -> Unit) {
    Text(
        stringResource(R.string.main_last_update, newestCheckedAt(status.components)?.let { timeFormat.format(it) } ?: "—"),
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        style = MaterialTheme.typography.bodySmall,
    )
    LazyColumn {
        items(status.components, key = { it.id }) { c ->
            ComponentRow(c, rowAppearance(c, now, forceGrey), onClick = if (c.id == "home_assistant") onOpenEntities else null)
        }
    }
}

@Composable
private fun ComponentRow(c: ComponentStatus, appearance: RowAppearance, onClick: (() -> Unit)?) {
    val grey = appearance.grey
    val dot = when (appearance.dot) {
        RowDot.Green -> GREEN
        RowDot.Red -> RED
        RowDot.Grey -> GREY
    }
    val line2 = if (c.id == "freebox" && c.metrics.containsKey("down_mbps") && c.metrics.containsKey("up_mbps")) {
        stringResource(
            R.string.main_freebox_rates,
            formatRate(c.metrics.getValue("down_mbps")),
            formatRate(c.metrics.getValue("up_mbps")),
        )
    } else {
        c.detail
    }
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (grey) 0.55f else 1f)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(14.dp).background(dot, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(c.label, style = MaterialTheme.typography.titleMedium)
            if (!line2.isNullOrBlank()) Text(line2, style = MaterialTheme.typography.bodyMedium)
            if (grey) {
                Text(
                    stringResource(R.string.main_checked_at, formatTime(c.checkedAt)),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun formatRate(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else "%.1f".format(v)
