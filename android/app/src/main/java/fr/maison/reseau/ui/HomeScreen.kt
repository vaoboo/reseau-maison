package fr.maison.reseau.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.ConnectivityVpnProbe
import fr.maison.reseau.MainUiState
import fr.maison.reseau.MainViewModel
import fr.maison.reseau.R
import fr.maison.reseau.RowDot
import fr.maison.reseau.StatsUiState
import fr.maison.reseau.StatsViewModel
import fr.maison.reseau.StatusResponse
import fr.maison.reseau.VpnState
import fr.maison.reseau.parseInstantOrNull
import fr.maison.reseau.rowAppearance
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

private const val REFRESH_MS = 30_000L
private const val TICK_MS = 10_000L

/** Shown (grey, "Inconnu") when the agent is unreachable and nothing is cached. */
private val PLACEHOLDERS = listOf("freebox", "home_assistant", "tapo", "agent").map {
    ComponentStatus(it, it, false, null, emptyMap(), "")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    statsViewModel: StatsViewModel,
    onOpenSettings: () -> Unit,
    onOpenEntities: () -> Unit,
    entityNames: Map<String, String> = emptyMap(),
    onOpenStats: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val statsState by statsViewModel.uiState.collectAsStateWithLifecycle()
    val kpis by statsViewModel.homeKpis.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    // /status every 30 s, only while visible (B6).
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_MS)
            }
        }
    }
    // /stats: once at opening, never polled; retried once when the agent comes back with no KPIs.
    LaunchedEffect(statsViewModel) { statsViewModel.refreshKpis() }
    val hasData = state is MainUiState.Data
    LaunchedEffect(hasData) { if (hasData && kpis == null) statsViewModel.refreshKpis() }

    // Ticker so staleness is recomputed as time passes.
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

    fun refreshAll() {
        scope.launch {
            refreshing = true
            joinAll(viewModel.refresh(), statsViewModel.refreshKpis())
            refreshing = false
        }
    }

    val colors = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        var menuOpen by remember { mutableStateOf(false) }
        TopBar(stringResource(R.string.home_title)) {
            TopBarAction(AppIcons.Refresh, stringResource(R.string.main_refresh), ::refreshAll)
            Box {
                TopBarAction(AppIcons.MoreVert, stringResource(R.string.home_more)) { menuOpen = true }
                DropdownMenu(menuOpen, { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.main_settings)) },
                        onClick = { menuOpen = false; onOpenSettings() },
                    )
                }
            }
        }
        PullToRefreshBox(isRefreshing = refreshing, onRefresh = ::refreshAll, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                when (val s = state) {
                    MainUiState.Loading -> Box(Modifier.fillMaxWidth().padding(48.dp), Alignment.Center) { CircularProgressIndicator() }
                    MainUiState.Unauthorized -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.main_unauthorized), color = colors.error)
                        Button(onClick = onOpenSettings) { Text(stringResource(R.string.stats_unauthorized_settings)) }
                    }
                    is MainUiState.Data -> HomeContent(s.status, true, vpnActive, now, statsState, kpisOrNull(kpis), onOpenEntities, entityNames, onOpenStats)
                    is MainUiState.Unreachable -> HomeContent(s.lastKnown, false, vpnActive, now, statsState, kpisOrNull(kpis), onOpenEntities, entityNames, onOpenStats)
                }
            }
        }
    }
}

private fun kpisOrNull(k: fr.maison.reseau.HomeKpis?) = k

@Composable
private fun HomeContent(
    status: StatusResponse?,
    reachable: Boolean,
    vpnActive: Boolean,
    now: Instant,
    statsState: StatsUiState,
    kpis: fr.maison.reseau.HomeKpis?,
    onOpenEntities: () -> Unit,
    entityNames: Map<String, String>,
    onOpenStats: () -> Unit,
) {
    var tapoOpen by remember { mutableStateOf(false) }
    // V3.3: two columns in Expanded (tablet in landscape), summary on the left and components on the right;
    // elsewhere the two parts follow each other in the screen column, as in V3.2.
    if (LocalAppLayout.current == AppLayout.Expanded) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) { HomeSummary(status, reachable, vpnActive, now, statsState, kpis) }
            Column(Modifier.weight(1f)) {
                HomeComponents(status, reachable, now, onOpenEntities, onOpenStats, { tapoOpen = true }, titleTop = 8.dp)
            }
        }
    } else {
        HomeSummary(status, reachable, vpnActive, now, statsState, kpis)
        HomeComponents(status, reachable, now, onOpenEntities, onOpenStats, { tapoOpen = true })
    }
    val tapo = status?.components?.firstOrNull { it.id == "tapo" }
    if (tapoOpen && tapo != null) TapoSheet(tapo, entityNames) { tapoOpen = false }
}

/** Status banner (with the VPN pill) and the two KPI cards. */
@Composable
private fun HomeSummary(
    status: StatusResponse?,
    reachable: Boolean,
    vpnActive: Boolean,
    now: Instant,
    statsState: StatsUiState,
    kpis: fr.maison.reseau.HomeKpis?,
) {
    val lastResponse = if (reachable) null else status?.generatedAt?.let(::parseInstantOrNull)
    val banner = homeBanner(status, vpnActive, reachable, now, lastResponse)
    StatusBanner(banner.level, banner.title, banner.detail, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), liveTitle = true) {
        VpnPill(vpnActive, reachable)
    }
    val unavailable = statsState is StatsUiState.Unavailable
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatCard(
            stringResource(R.string.kpi_availability),
            if (unavailable) formatPct(null) else formatPct(kpis?.boxAvailability30),
            stringResource(R.string.kpi_availability_sub),
            Modifier.weight(1f),
        )
        StatCard(
            stringResource(R.string.kpi_speed),
            if (unavailable) formatMbps(null) else formatMbps(kpis?.avgDownMbps7),
            stringResource(R.string.kpi_speed_sub),
            Modifier.weight(1f),
        )
    }
}

/** "Composants" title and card; [onOpenTapo] opens the Tapo panel. [titleTop]: 8 dp beside the banner (Expanded). */
@Composable
private fun HomeComponents(
    status: StatusResponse?,
    reachable: Boolean,
    now: Instant,
    onOpenEntities: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenTapo: () -> Unit,
    titleTop: androidx.compose.ui.unit.Dp = 24.dp,
) {
    val colors = LocalAppColors.current
    Text(
        stringResource(R.string.home_components),
        Modifier.padding(start = 24.dp, end = 24.dp, top = titleTop, bottom = 8.dp),
        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant),
    )
    AppCard(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        val comps = status?.components ?: PLACEHOLDERS
        comps.forEachIndexed { i, c ->
            if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(colors.divider))
            val onClick: (() -> Unit)? = when (c.id) {
                "freebox" -> onOpenStats
                "home_assistant" -> onOpenEntities
                "tapo" -> if (status != null) onOpenTapo else null
                else -> null
            }
            ComponentRow(c, now, !reachable, onClick = onClick)
        }
    }
}

@Composable
private fun VpnPill(active: Boolean, agentReachable: Boolean) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(8.dp)
    val level = vpnPill(active, agentReachable).first
    val label = stringResource(
        when (level) {
            StatusLevel.Ok -> R.string.vpn_active
            StatusLevel.Unknown -> R.string.vpn_local
            StatusLevel.Error -> R.string.vpn_inactive
        },
    )
    val fg = when (level) {
        StatusLevel.Ok -> colors.onOkContainer
        StatusLevel.Error -> colors.onErrorContainer
        StatusLevel.Unknown -> colors.onSurfaceVariant
    }
    Row(
        Modifier.height(32.dp).let {
            when (level) {
                StatusLevel.Ok -> it.border(1.dp, colors.okBorder, shape)
                StatusLevel.Error -> it.clip(shape).background(colors.errorContainer, shape)
                StatusLevel.Unknown -> it.clip(shape).background(colors.neutralChip, shape)
            }
        }.padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Local network (no VPN, agent reachable): a house, not the VPN padlock (V3.2-17).
        Icon(if (level == StatusLevel.Unknown) AppIcons.Home else AppIcons.Lock, null, Modifier.size(18.dp), tint = fg)
        Text(
            label,
            style = TextStyle(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = fg),
        )
    }
}

@Composable
private fun StatCard(label: String, value: String, sub: String, modifier: Modifier) {
    val colors = LocalAppColors.current
    AppCard(modifier) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant))
            Text(value, style = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, color = colors.onSurface))
            Text(sub, style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.onSurfaceVariant))
        }
    }
}

private fun componentIcon(id: String): ImageVector = when (id) {
    "freebox" -> AppIcons.Server
    "home_assistant" -> AppIcons.Home
    "tapo" -> AppIcons.Wifi
    else -> AppIcons.Computer
}

@Composable
private fun ComponentRow(c: ComponentStatus, now: Instant, unreachable: Boolean, onClick: (() -> Unit)?) {
    val title = when (c.id) {
        "freebox" -> stringResource(R.string.component_freebox)
        "home_assistant" -> stringResource(R.string.component_home_assistant)
        "tapo" -> stringResource(R.string.component_tapo)
        "agent" -> stringResource(R.string.component_agent)
        else -> c.label
    }
    val m = c.metrics
    val ago = parseInstantOrNull(c.checkedAt)?.let { formatDuration(Duration.between(it, now).seconds.coerceAtLeast(0)) }
    val subtitle = when {
        c.id == "freebox" && "down_mbps" in m && "line_down_mbps" in m ->
            stringResource(R.string.detail_freebox_line, formatLineRate(m["line_down_mbps"]).orEmpty(), formatMbps(m["down_mbps"]))
        c.id == "freebox" && "down_mbps" in m && "up_mbps" in m ->
            stringResource(R.string.detail_freebox_traffic, formatMbps(m["down_mbps"]), formatMbps(m["up_mbps"]))
        c.id == "home_assistant" && "entities" in m -> stringResource(R.string.detail_entities, m.getValue("entities").toInt())
        c.id == "tapo" && "online" in m && "total" in m ->
            stringResource(R.string.detail_tapo, m.getValue("online").toInt(), m.getValue("total").toInt())
        c.id == "agent" && ago != null -> stringResource(R.string.detail_checked, ago)
        else -> c.detail?.takeIf { it.isNotBlank() } ?: formatPct(null)
    }
    val tapoCounts = if (c.id == "tapo") m["online"]?.toInt()?.let { o -> m["total"]?.toInt()?.let { o to it } } else null
    val chip = when (rowAppearance(c, now, unreachable).dot) {
        RowDot.Green -> StatusLevel.Ok to stringResource(R.string.chip_online)
        RowDot.Red -> StatusLevel.Error to
            (tapoCounts?.let { (o, t) -> tapoChipText(o, t) } ?: stringResource(R.string.chip_offline))
        RowDot.Grey -> StatusLevel.Unknown to stringResource(R.string.chip_unknown)
    }
    // V3.2-17: the name stays whole (2 lines at most) and the subtitle may wrap, next to a compact pill.
    ListRow(
        title,
        subtitle = subtitle,
        titleMaxLines = 2,
        subtitleMaxLines = 2,
        leading = { IconBadge(componentIcon(c.id)) },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                StatusChip(chip.first, chip.second, compact = true)
                // A chevron marks the rows that open something (Freebox, Home Assistant, Tapo).
                if (onClick != null) Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = LocalAppColors.current.onSurfaceVariant)
            }
        },
        onClick = onClick,
    )
}
