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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.maison.reseau.ui.AppIcons
import fr.maison.reseau.ui.HomeBanner
import fr.maison.reseau.ui.HomeBannerView
import fr.maison.reseau.ui.StatusColors
import fr.maison.reseau.ui.Thresholds
import fr.maison.reseau.ui.color
import fr.maison.reseau.ui.containerColor
import fr.maison.reseau.ui.formatMbps
import fr.maison.reseau.ui.formatDuration
import fr.maison.reseau.ui.formatPct
import fr.maison.reseau.ui.homeBanner
import fr.maison.reseau.ui.onContainerColor
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlinx.coroutines.delay

private const val REFRESH_MS = 30_000L
private const val TICK_MS = 10_000L

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    statsViewModel: StatsViewModel,
    onOpenSettings: () -> Unit,
    onOpenEntities: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val statsState by statsViewModel.uiState.collectAsStateWithLifecycle()
    val kpis by statsViewModel.homeKpis.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Auto refresh every 30 s, only while the screen is at least STARTED (visible).
    LaunchedEffect(viewModel, statsViewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_MS)
            }
        }
    }

    // KPIs (/stats): once when Home opens, no 30 s loop.
    LaunchedEffect(statsViewModel) { statsViewModel.refreshKpis() }
    // Retry once when the agent comes back while the KPIs were never loaded.
    val hasData = state is MainUiState.Data
    LaunchedEffect(hasData) { if (hasData && kpis == null) statsViewModel.refreshKpis() }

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
    val context = LocalContext.current
    val vpn = remember(context) { VpnState(ConnectivityVpnProbe(context)) }
    val vpnActive = remember(now) { vpn.active }

    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Header(vpnActive, onOpenSettings)
        when (val s = state) {
            MainUiState.Loading -> Text(stringResource(R.string.main_loading))
            MainUiState.Unauthorized ->
                Text(stringResource(R.string.main_unauthorized), color = MaterialTheme.colorScheme.error)
            is MainUiState.Data -> HomeContent(s.status, now, false, statsState, kpis, onOpenEntities)
            is MainUiState.Unreachable -> {
                HomeBannerView(HomeBanner.Unreachable)
                Text(stringResource(R.string.main_banner_unreachable), style = MaterialTheme.typography.bodySmall)
                s.lastKnown?.let { HomeContent(it, now, true, statsState, kpis, onOpenEntities, showBanner = false) }
            }
        }
    }
}

@Composable
private fun Header(vpnActive: Boolean, onOpenSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.home_title), style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
        val level = if (vpnActive) Thresholds.Level.Good else Thresholds.Level.Unknown
        Row(
            Modifier.background(level.containerColor(), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(AppIcons.VpnKey, null, Modifier.size(16.dp), tint = onContainerColor())
            Text(
                stringResource(if (vpnActive) R.string.vpn_active else R.string.vpn_inactive),
                style = MaterialTheme.typography.labelMedium,
                color = onContainerColor(),
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(AppIcons.Gear, stringResource(R.string.main_settings))
        }
    }
}

@Composable
private fun HomeContent(
    status: StatusResponse,
    now: Instant,
    unreachable: Boolean,
    statsState: StatsUiState,
    kpis: HomeKpis?,
    onOpenEntities: () -> Unit,
    showBanner: Boolean = true,
) {
    if (showBanner) HomeBannerView(homeBanner(status.components, now))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val unavailable = statsState is StatsUiState.Unavailable
        KpiCard(
            stringResource(R.string.kpi_availability),
            if (unavailable) null else kpis?.let { formatPct(it.boxAvailability30) } ?: "—",
            if (unavailable) null else Thresholds.level(kpis?.boxAvailability30).color(),
            Modifier.weight(1f),
        )
        KpiCard(
            stringResource(R.string.kpi_speed),
            if (unavailable) null else kpis?.let { formatMbps(it.avgDownMbps7) } ?: "—",
            null,
            Modifier.weight(1f),
        )
    }
    status.components.forEach { c ->
        ComponentCard(c, rowAppearance(c, now, unreachable), now, onClick = if (c.id == "home_assistant") onOpenEntities else null)
    }
}

/** [value] null means the stats are unavailable. */
@Composable
private fun KpiCard(label: String, value: String?, valueColor: androidx.compose.ui.graphics.Color?, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            if (value == null) {
                Text(stringResource(R.string.stats_unavailable), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun componentIcon(id: String): ImageVector = when (id) {
    "freebox" -> AppIcons.Wifi
    "home_assistant" -> AppIcons.Home
    "tapo" -> AppIcons.Plug
    else -> AppIcons.Server
}

@Composable
private fun componentLabel(c: ComponentStatus): String = when (c.id) {
    "freebox" -> stringResource(R.string.component_freebox)
    "home_assistant" -> stringResource(R.string.component_home_assistant)
    "tapo" -> stringResource(R.string.component_tapo)
    "agent" -> stringResource(R.string.component_agent)
    else -> c.label
}

@Composable
private fun componentDetail(c: ComponentStatus): String? {
    val m = c.metrics
    return when {
        c.id == "freebox" && "down_mbps" in m && "up_mbps" in m ->
            "${formatRate(m.getValue("down_mbps"))}↓ / ${formatRate(m.getValue("up_mbps"))}↑ Mb/s"
        c.id == "home_assistant" && "entities" in m ->
            stringResource(R.string.detail_entities, m.getValue("entities").toInt())
        c.id == "tapo" && "online" in m && "total" in m ->
            stringResource(R.string.detail_tapo, m.getValue("online").toInt(), m.getValue("total").toInt())
        else -> c.detail
    }
}

@Composable
private fun ComponentCard(c: ComponentStatus, appearance: RowAppearance, now: Instant, onClick: (() -> Unit)?) {
    val dot = when (appearance.dot) {
        RowDot.Green -> StatusColors.Good
        RowDot.Red -> StatusColors.Bad
        RowDot.Grey -> StatusColors.Unknown
    }
    val ago = parseInstantOrNull(c.checkedAt)?.let { formatDuration(Duration.between(it, now).seconds.coerceAtLeast(0)) }
    Card(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .alpha(if (appearance.grey) 0.6f else 1f),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(componentIcon(c.id), null, Modifier.size(28.dp))
            Column(Modifier.weight(1f)) {
                Text(componentLabel(c), style = MaterialTheme.typography.titleMedium)
                componentDetail(c)?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                if (ago != null) {
                    Text(stringResource(R.string.detail_checked, ago), style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(Modifier.size(14.dp).background(dot, CircleShape))
        }
    }
}

private fun formatRate(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else String.format(Locale.FRANCE, "%.1f", v)
