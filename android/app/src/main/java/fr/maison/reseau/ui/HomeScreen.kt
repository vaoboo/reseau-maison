package fr.maison.reseau.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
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
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.parseInstantOrNull
import fr.maison.reseau.rowAppearance
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

private const val REFRESH_MS = 30_000L
private const val TICK_MS = 10_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    statsViewModel: StatsViewModel,
    onOpenSettings: () -> Unit,
    onOpenEntities: () -> Unit,
    entityNames: Map<String, String> = emptyMap(),
    onOpenStats: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onOpenNetwork: () -> Unit = {},
    networkSummary: String? = null,
    suivis: SuivisCounts? = null,
    unavailableEntities: Int? = null,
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
                    MainUiState.NotConfigured -> HomeContent(null, false, vpnActive, now, statsState, kpisOrNull(kpis), onOpenEntities, entityNames, onOpenStats, onOpenSettings, onOpenDevices, onOpenNetwork, networkSummary = networkSummary, configured = false, suivis = suivis, unavailableEntities = unavailableEntities)
                    MainUiState.Unauthorized -> Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.main_unauthorized), color = colors.error)
                        Button(onClick = onOpenSettings) { Text(stringResource(R.string.stats_unauthorized_settings)) }
                    }
                    is MainUiState.Data -> HomeContent(s.status, true, vpnActive, now, statsState, kpisOrNull(kpis), onOpenEntities, entityNames, onOpenStats, onOpenSettings, onOpenDevices, onOpenNetwork, networkSummary = networkSummary, suivis = suivis, unavailableEntities = unavailableEntities)
                    is MainUiState.Unreachable -> HomeContent(s.lastKnown, false, vpnActive, now, statsState, kpisOrNull(kpis), onOpenEntities, entityNames, onOpenStats, onOpenSettings, onOpenDevices, onOpenNetwork, networkSummary = networkSummary, suivis = suivis, unavailableEntities = unavailableEntities)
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
    onOpenSettings: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenNetwork: () -> Unit,
    networkSummary: String? = null,
    configured: Boolean = true,
    suivis: SuivisCounts? = null,
    unavailableEntities: Int? = null,
) {
    var tapoOpen by remember { mutableStateOf(false) }
    // V3.3: two columns in Expanded (tablet in landscape), summary on the left and components on the right;
    // elsewhere the two parts follow each other in the screen column, as in V3.2.
    if (LocalAppLayout.current == AppLayout.Expanded) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) { HomeSummary(status, reachable, vpnActive, now, statsState, kpis, onOpenStats, onOpenSettings, configured, unavailableEntities) }
            Column(Modifier.weight(1f)) {
                HomeComponents(status, reachable, now, onOpenEntities, onOpenStats, onOpenDevices, onOpenNetwork, networkSummary, { tapoOpen = true }, titleTop = 8.dp, suivis = suivis)
            }
        }
    } else {
        HomeSummary(status, reachable, vpnActive, now, statsState, kpis, onOpenStats, onOpenSettings, configured, unavailableEntities)
        HomeComponents(status, reachable, now, onOpenEntities, onOpenStats, onOpenDevices, onOpenNetwork, networkSummary, { tapoOpen = true }, suivis = suivis)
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
    onOpenStats: () -> Unit,
    onOpenSettings: () -> Unit,
    configured: Boolean,
    unavailableEntities: Int? = null,
) {
    var healthOpen by remember { mutableStateOf(false) }
    val lastResponse = if (reachable) null else status?.generatedAt?.let(::parseInstantOrNull)
    val banner = homeBanner(status, vpnActive, reachable, now, lastResponse, configured = configured, strings = bannerStrings())
    val health = healthScoreFromStatus(status, configured, reachable, now, unavailableEntities, if (statsState is StatsUiState.Unavailable) null else kpis?.boxAvailability30)
    StatusBanner(banner.level, banner.title, banner.detail, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), liveTitle = true) {
        HealthChip(health) { if (health != null) healthOpen = true }
        VpnPill(vpnActive, reachable)
        if (banner.settingsButton) {
            TextButton(onClick = onOpenSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.banner_open_settings), color = LocalAppColors.current.onContainer(banner.level))
            }
        }
    }
    if (healthOpen && health != null) HealthScoreSheet(health, kpis?.boxAvailability30) { healthOpen = false }
    val unavailable = statsState is StatsUiState.Unavailable
    // VAO-22 : la lÃ©gende n'apparaÃ®t que quand le chiffre manque (aucune lÃ©gende parasite sur des donnÃ©es prÃ©sentes).
    val caption = kpiCaption(statsState).takeIf { unavailable || kpis == null }
    // VAO-20: in Expanded each KPI card is bounded to 320 dp (already the case through the two V3.3
    // columns; the bound keeps the criterion if the column widens). Unchanged in Compact/Medium.
    val kpiBounded = LocalAppLayout.current == AppLayout.Expanded
    Row(
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StatCard(
            stringResource(R.string.kpi_availability),
            if (unavailable) formatPct(null) else formatPct(kpis?.boxAvailability30),
            stringResource(R.string.kpi_availability_sub),
            caption,
            onOpenStats,
            Modifier.weight(1f).then(if (kpiBounded) Modifier.widthIn(max = 320.dp) else Modifier),
        )
        StatCard(
            stringResource(R.string.kpi_speed),
            if (unavailable) formatMbps(null) else formatMbps(kpis?.avgDownMbps7),
            stringResource(R.string.kpi_speed_sub),
            caption,
            onOpenStats,
            Modifier.weight(1f).then(if (kpiBounded) Modifier.widthIn(max = 320.dp) else Modifier),
        )
    }
}

/**
 * Single "Appareils" section (VAO-57, pÃ©rimÃ¨tre VAO-59) : four infrastructure rows, then the
 * Scan row (network inventory, VAO-51), then one row for followed devices. The Scan row used
 * to be a separate card under its own "Scan" title; it now lives inside this card.
 */
@Composable
private fun HomeComponents(
    status: StatusResponse?,
    reachable: Boolean,
    now: Instant,
    onOpenEntities: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenNetwork: () -> Unit,
    networkSummary: String?,
    onOpenTapo: () -> Unit,
    titleTop: androidx.compose.ui.unit.Dp = 24.dp,
    suivis: SuivisCounts? = null,
) {
    val colors = LocalAppColors.current
    val section = homeDevicesSection(status)
    Text(
        stringResource(R.string.home_components),
        Modifier.padding(start = 24.dp, end = 24.dp, top = titleTop, bottom = 8.dp),
        style = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant),
    )
    AppCard(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
        homeCardRows(section).forEachIndexed { i, row ->
            if (i > 0) Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(colors.divider))
            when (row) {
                is HomeCardRow.Infra -> {
                    val c = row.component
                    // VAO-63 : Â« agent Â» ouvre Statistiques comme Freebox (voir homeInfraAction).
                    val onClick: (() -> Unit)? = when (homeInfraAction(c.id, hasStatus = status != null)) {
                        HomeInfraAction.Stats -> onOpenStats
                        HomeInfraAction.Entities -> onOpenEntities
                        HomeInfraAction.TapoPanel -> onOpenTapo
                        HomeInfraAction.None -> null
                    }
                    ComponentRow(c, now, !reachable, onClick = onClick)
                }
                HomeCardRow.Scan -> ListRow(
                    stringResource(R.string.home_network),
                    // VAO-55 + VAO-66 : l'Ã©tat de l'agent complÃ¨te la synthÃ¨se rÃ©seau en forme
                    // courte liÃ©e (Â« Agent : en ligne Â· il y a â€¦ Â»), quand /status le fournit.
                    subtitle = scanRowSubtitle(
                        networkSummary ?: stringResource(R.string.home_network_unknown),
                        status?.components?.firstOrNull { it.id == "agent" }?.let {
                            agentStatusText(it.agentStatus, it.agentLastSuccess, it.agentLastSeen, now, bannerStrings())
                        },
                    ),
                    titleMaxLines = 2,
                    subtitleMaxLines = 2,
                    leading = { IconBadge(AppIcons.Router) },
                    trailing = { Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant) },
                    onClick = onOpenNetwork,
                )
                HomeCardRow.Followed -> {
                    // VAO-78 : compteurs de la seule sÃ©lection de suivi, jamais des composants /status.
                    val total = suivis?.total ?: 0
                    val online = suivis?.online ?: 0
                    val offline = suivis?.offline ?: 0
                    // VAO-86 : plus de pastille d'Ã©tat sur la ligne Suivis ; titre, compteurs et chevron restent.
                    ListRow(
                        stringResource(R.string.home_devices_followed),
                        subtitle = followedRowSubtitle(
                            reachable, total, online, offline,
                            stringResource(R.string.home_devices_summary),
                            stringResource(R.string.devices_empty),
                        ),
                        titleMaxLines = 2,
                        subtitleMaxLines = 2,
                        leading = { IconBadge(AppIcons.Eye) },
                        trailing = { Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant) },
                        onClick = onOpenDevices,
                    )
                }
            }
        }
    }
}


@Composable
internal fun bannerStrings() = UiStrings(
    allOnline = stringResource(R.string.banner_all_online),
    notConfigured = stringResource(R.string.banner_not_configured),
    notConfiguredDetail = stringResource(R.string.banner_not_configured_detail),
    unreachable = stringResource(R.string.banner_unreachable),
    unreachableVpn = stringResource(R.string.banner_unreachable_vpn),
    unreachablePc = stringResource(R.string.banner_unreachable_pc),
    unreachableLast = stringResource(R.string.banner_unreachable_last),
    stale = stringResource(R.string.banner_stale),
    staleDetail = stringResource(R.string.banner_stale_detail),
    staleUnknown = stringResource(R.string.banner_stale_unknown),
    componentsOne = stringResource(R.string.banner_components_one),
    componentsMany = stringResource(R.string.banner_components_many),
    downOne = stringResource(R.string.banner_down_one),
    downMany = stringResource(R.string.banner_down_many),
    tapoDown = stringResource(R.string.banner_tapo_down),
    openSettings = stringResource(R.string.banner_open_settings),
    componentFreebox = stringResource(R.string.component_freebox),
    componentHomeAssistant = stringResource(R.string.component_home_assistant),
    componentTapo = stringResource(R.string.component_tapo),
    componentAgent = stringResource(R.string.component_agent),
    chipOnline = stringResource(R.string.chip_online),
    chipOffline = stringResource(R.string.chip_offline),
    chipUnknown = stringResource(R.string.chip_unknown),
    tapoOthersOne = stringResource(R.string.tapo_others_one),
    tapoOthersMany = stringResource(R.string.tapo_others_many),
    tapoAllOnline = stringResource(R.string.tapo_all_online),
    agentLabel = stringResource(R.string.agent_label),
    agentStatusOk = stringResource(R.string.agent_status_ok),
    agentStatusError = stringResource(R.string.agent_status_error),
    agentStatusOffline = stringResource(R.string.agent_status_offline),
    agentLastSuccess = stringResource(R.string.agent_last_success),
)


@Preview(name = "Banniere non configuree clair", showBackground = true)
@Composable
private fun BannerNotConfiguredPreview() {
    AppTheme(ThemeMode.Light) {
        val s = bannerStrings()
        val b = homeBanner(null, vpn = false, agentReachable = false, now = java.time.Instant.EPOCH, configured = false, strings = s)
        StatusBanner(b.level, b.title, b.detail) {
            TextButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s.openSettings, color = LocalAppColors.current.onContainer(b.level))
            }
        }
    }
}

@Preview(name = "Banniere non configuree sombre 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun BannerNotConfiguredDarkPreview() {
    AppTheme(ThemeMode.Dark) {
        val s = bannerStrings()
        val b = homeBanner(null, vpn = false, agentReachable = false, now = java.time.Instant.EPOCH, configured = false, strings = s)
        StatusBanner(b.level, b.title, b.detail) {
            TextButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s.openSettings, color = LocalAppColors.current.onContainer(b.level))
            }
        }
    }
}

@Preview(name = "Banniere injoignable clair", showBackground = true)
@Composable
private fun BannerUnreachablePreview() {
    AppTheme(ThemeMode.Light) {
        val s = bannerStrings()
        val b = homeBanner(null, vpn = true, agentReachable = false, now = java.time.Instant.EPOCH, strings = s)
        StatusBanner(b.level, b.title, b.detail) {
            TextButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s.openSettings, color = LocalAppColors.current.onContainer(b.level))
            }
        }
    }
}

@Preview(name = "Banniere injoignable sombre 1.3", showBackground = true, fontScale = 1.3f)
@Composable
private fun BannerUnreachableDarkPreview() {
    AppTheme(ThemeMode.Dark) {
        val s = bannerStrings()
        val b = homeBanner(null, vpn = false, agentReachable = false, now = java.time.Instant.EPOCH, strings = s)
        StatusBanner(b.level, b.title, b.detail) {
            TextButton(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s.openSettings, color = LocalAppColors.current.onContainer(b.level))
            }
        }
    }
}
// VAO-66 (R5) : rangÃ©e Scan Ã  la police 1,3 sur la largeur du S25 (412 dp) â€”
// forme courte liÃ©e (scanRowSubtitle), aucune cÃ©sure dans Â« il y a â€¦ Â».
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 412)
@Composable
private fun ScanRowLargeFontPreview() {
    AppTheme(ThemeMode.Light) { ScanRowPreviewContent() }
}

@Preview(showBackground = true, fontScale = 1.3f, widthDp = 412)
@Composable
private fun ScanRowLargeFontDarkPreview() {
    AppTheme(ThemeMode.Dark) { ScanRowPreviewContent() }
}

@Composable
private fun ScanRowPreviewContent() {
    val now = java.time.Instant.parse("2026-12-11T10:00:00Z")
    AppCard {
        ListRow(
            stringResource(R.string.home_network),
            subtitle = scanRowSubtitle(
                stringResource(R.string.home_network_count, 41),
                agentStatusText("ok", now.epochSecond - 18, now.epochSecond - 2, now, UiStrings()),
            ),
            titleMaxLines = 2,
            subtitleMaxLines = 2,
            leading = { IconBadge(AppIcons.Router) },
            trailing = { Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = LocalAppColors.current.onSurfaceVariant) },
        )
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

/**
 * KPI card (VAO-22): the whole card opens Statistics with the same chevron affordance as the Freebox
 * row; [caption] explains a missing figure and TalkBack reads title, value and state as one phrase.
 */
@Composable
private fun StatCard(label: String, value: String, sub: String, caption: KpiCaption?, onClick: () -> Unit, modifier: Modifier) {
    val colors = LocalAppColors.current
    val state = when (caption) {
        KpiCaption.Unavailable -> stringResource(R.string.home_kpi_stats_unavailable)
        KpiCaption.Waiting -> stringResource(R.string.home_kpi_waiting)
        null -> null
    }
    AppCard(modifier.clip(RoundedCornerShape(24.dp)).clickable(onClick = onClick)) {
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                .clearAndSetSemantics { contentDescription = kpiCardDescription(label, value, state) },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = colors.onSurfaceVariant))
                Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
            }
            Text(value, style = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, color = colors.onSurface))
            if (state != null) Text(state, style = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, color = colors.onSurfaceVariant))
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
    // VAO-110 (UX-03) : durées et débits d'un bloc à la police 1,3 (« 1 j 9 h », « 4 Mb/s »).
    val ago = parseInstantOrNull(c.checkedAt)?.let { bondUnits(formatDuration(Duration.between(it, now).seconds.coerceAtLeast(0))) }
    val subtitle = when {
        c.id == "freebox" && "down_mbps" in m && "line_down_mbps" in m ->
            stringResource(R.string.detail_freebox_line, bondUnits(formatLineRate(m["line_down_mbps"]).orEmpty()), bondUnits(formatMbps(m["down_mbps"])))
        c.id == "freebox" && "down_mbps" in m && "up_mbps" in m ->
            stringResource(R.string.detail_freebox_traffic, bondUnits(formatMbps(m["down_mbps"])), bondUnits(formatMbps(m["up_mbps"])))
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
            (tapoCounts?.let { (o, t) -> tapoChipText(o, t, bannerStrings()) } ?: stringResource(R.string.chip_offline))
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
                // A chevron marks the rows that open something (Freebox, Home Assistant, Tapo, Agent (PC)).
                if (onClick != null) Icon(AppIcons.ChevronRight, null, Modifier.size(20.dp), tint = LocalAppColors.current.onSurfaceVariant)
            }
        },
        onClick = onClick,
    )
}

