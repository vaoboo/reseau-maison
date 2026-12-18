package fr.maison.reseau.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.maison.reseau.AgentApi
import fr.maison.reseau.ApiResult
import fr.maison.reseau.DEFAULT_PERIOD
import fr.maison.reseau.DeviceIdPrefs
import fr.maison.reseau.EntityDetailViewModel
import fr.maison.reseau.EntityFilter
import fr.maison.reseau.EntityListState
import fr.maison.reseau.EntityListViewModel
import fr.maison.reseau.FollowedViewModel
import fr.maison.reseau.MainViewModel
import fr.maison.reseau.OfferPrefs
import fr.maison.reseau.OPENING_FILTER
import fr.maison.reseau.PickSummary
import fr.maison.reseau.R
import fr.maison.reseau.SettingsStore
import fr.maison.reseau.StatsUiState
import fr.maison.reseau.StatsViewModel
import fr.maison.reseau.ThemeMode
import fr.maison.reseau.ThemePrefs
import fr.maison.reseau.clampPeriod
import fr.maison.reseau.displayName
import fr.maison.reseau.isUnavailable
import fr.maison.reseau.onlineNetworkCounts
import fr.maison.reseau.pickEntitySummary
import java.time.Clock

enum class Screen { Home, Stats, Entities, Detail, Settings, Devices, Network, Followed }

// V3.4, rule R4 (large fonts): navigation labels stay on one line and shrink by themselves from 12 sp to 10 sp.
const val NAV_LABEL_MAX_SP = 12
const val NAV_LABEL_MIN_SP = 10
const val NAV_LABEL_STEP_SP = 1

/**
 * System Back target from [screen]; [settingsFrom] is where Settings was opened from, [detailFrom] where the
 * Detail was opened from (Entities, or Stats for the "À surveiller" card). Null: leave the app.
 */
fun back(screen: Screen, settingsFrom: Screen, detailFrom: Screen = Screen.Entities): Screen? = when (screen) {
    Screen.Home -> null
    Screen.Detail -> detailFrom
    Screen.Settings -> settingsFrom
    Screen.Stats, Screen.Entities, Screen.Devices, Screen.Network, Screen.Followed -> Screen.Home
}

/**
 * V3.5 (VAO-19): opening filter of Entities when it is entered from [from], null when the current list is kept
 * (same screen, or back from Detail): the chips, the search and the position then stay as they were.
 */
internal fun nextOpeningFilter(from: Screen, target: Screen, requested: EntityFilter): EntityFilter? =
    if (target == Screen.Entities && from != Screen.Entities && from != Screen.Detail) requested else null

/** VAO-95 : origine d'un détail ouvert par lien — à froid Accueil, à chaud l'écran courant (sauf Detail/Settings). */
fun deepLinkOrigin(cold: Boolean, current: Screen): Screen =
    if (cold || current == Screen.Detail || current == Screen.Settings) Screen.Home else current

// Saved as the enum name only; credentials never go into saved instance state.
private val ScreenSaver = Saver<Screen, String>(save = { it.name }, restore = { Screen.valueOf(it) })

@Composable
fun MainNav(store: SettingsStore, themePrefs: ThemePrefs, offerPrefs: OfferPrefs, deepTarget: fr.maison.reseau.DeepRequest? = null) {
    val themeMode by themePrefs.mode.collectAsStateWithLifecycle()
    val offer by offerPrefs.flow.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(store.baseUrl) }
    var token by remember { mutableStateOf(store.token) }
    var screen by rememberSaveable(stateSaver = ScreenSaver) {
        mutableStateOf(if (url.isBlank() || token.isBlank()) Screen.Settings else Screen.Home)
    }
    var settingsFrom by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf(Screen.Home) }
    var detailFrom by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf(Screen.Entities) }
    // Bumped each time the list is opened: it reloads once per opening and survives rotation.
    var entitiesOpening by rememberSaveable { mutableIntStateOf(0) }
    // V3.5 (VAO-19): chip set at the next opening of Entities ("Avec coupures" from the À surveiller link).
    var entitiesOpeningFilter by remember { mutableStateOf(OPENING_FILTER) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailOpening by rememberSaveable { mutableIntStateOf(0) }
    // V3.2-20 (G8): the Statistics scroll position lives here so that it survives a Detail round trip;
    // it starts at the top again when Statistics is opened from another screen (new key).
    var statsOpening by rememberSaveable { mutableIntStateOf(0) }
    // VAO-26: one period for Statistics, Entities and Detail, chosen in Statistics; survives rotation
    // and the Detail round trip, 60 days at launch.
    var period by rememberSaveable { mutableIntStateOf(DEFAULT_PERIOD) }
    val statsScroll = rememberSaveable(statsOpening, saver = ScrollState.Saver) { ScrollState(0) }
    val configured = url.isNotBlank() && token.isNotBlank()
    // V3.3: the width class of the window decides the layout; Compact (the phone) keeps the V3.2 rendering.
    val layout = layoutFor(LocalConfiguration.current.screenWidthDp)
    // VAO-76 : identifiant stable de CET appareil (UUID local) et sélection de suivi stockée par l'agent.
    val context = LocalContext.current
    val deviceId = remember(context) { DeviceIdPrefs.from(context).id() }
    val followedVm: FollowedViewModel = viewModel(
        key = "followed:$url:$token:$deviceId",
        factory = FollowedViewModel.Factory(AgentApi(url, token), deviceId),
    )
    LaunchedEffect(followedVm) { followedVm.load() }

    // VAO-92 : canal applicatif interrogé tant que l'app est ouverte (aucune dépendance WorkManager
    // autorisée) : synchronise seuil + opt-in à l'agent, affiche les événements filtrés, acquitte.
    LaunchedEffect(url, token, context) {
        if (url.isBlank() || token.isBlank()) return@LaunchedEffect
        val api = AgentApi(url, token)
        val prefsStore = fr.maison.reseau.NotificationPrefsStore(context)
        while (true) {
            val prefs = prefsStore.load()
            if (prefs.master) {
                api.putAppSettings(prefs.thresholdMinutes, prefs.optedEntities)
                val r = api.appEvents()
                if (r is fr.maison.reseau.ApiResult.Ok) {
                    val nowMs = System.currentTimeMillis()
                    r.value.events.filter { fr.maison.reseau.shouldNotify(it, prefs, nowMs) }
                        .forEach { fr.maison.reseau.NotificationPoster.post(context, it) }
                    if (r.value.events.isNotEmpty()) api.ackAppEvents(r.value.events.map { it.id })
                }
            }
            kotlinx.coroutines.delay(60_000)
        }
    }

    // V3.4 (VAO-6): every opening of Entities (tab, rail, Home row, "Voir tout") starts on OPENING_FILTER,
    // except "Voir tout" of À surveiller which asks for "Avec coupures" (V3.5, VAO-19).
    fun go(target: Screen, openingFilter: EntityFilter = OPENING_FILTER) {
        if (target == Screen.Stats && screen != Screen.Stats) statsOpening++
        nextOpeningFilter(screen, target, openingFilter)?.let {
            entitiesOpeningFilter = it
            entitiesOpening++
        }
        screen = target
    }
    fun openDetail(entityId: String, from: Screen) {
        selectedId = entityId
        detailOpening++
        detailFrom = from
        screen = Screen.Detail
    }
    // VAO-95 : deep links (notification, widget, caia://). Froid = premier passage de composition ;
    // chaud = onNewIntent (seq différent) -> détail poussé, position de l'écran d'origine conservée.
    var deepCold by remember { mutableStateOf(true) }
    var deepNetworkMac by remember { mutableStateOf<String?>(null) }
    var deepHandledSeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(deepTarget?.seq, configured) {
        val req = deepTarget ?: return@LaunchedEffect
        if (req.seq == deepHandledSeq) return@LaunchedEffect
        deepHandledSeq = req.seq
        if (!configured) return@LaunchedEffect // non configuré : Réglages d'abord, le lien est perdu (BA)
        val cold = deepCold
        deepCold = false
        when (val t = req.target) {
            is fr.maison.reseau.DeepTarget.Entity -> openDetail(t.entityId, deepLinkOrigin(cold, screen))
            is fr.maison.reseau.DeepTarget.Network -> {
                deepNetworkMac = t.mac
                screen = Screen.Network
            }
        }
    }

    fun openSettings() {
        settingsFrom = if (screen == Screen.Settings) settingsFrom else screen
        screen = Screen.Settings
    }

    BackHandler(enabled = configured && screen != Screen.Home) {
        back(screen, settingsFrom, detailFrom)?.let { screen = it }
    }
    // Tab of the bottom bar (Compact) or of the rail (Medium, Expanded); null: no navigation on this screen.
    val tab = if (configured) navTab(layout, screen, detailFrom) else null
    val rail = usesRail(layout)
    Scaffold(
        bottomBar = { if (tab != null && !rail) AppBottomBar(tab, onSelect = ::go) },
    ) { outerPadding ->
        Row(Modifier.fillMaxSize()) {
            if (tab != null && rail) AppNavRail(tab, onSelect = ::go)
            // Inner screens bring their own top bars and insets: only the bottom bar offset is applied here.
            val bottom = outerPadding.calculateBottomPadding()
            val maxWidth = contentMaxWidthDp(layout, screen, detailFrom)
            Box(
                Modifier.weight(1f).fillMaxHeight().padding(bottom = bottom).consumeWindowInsets(PaddingValues(bottom = bottom)),
                contentAlignment = Alignment.TopCenter,
            ) {
                CompositionLocalProvider(LocalAppLayout provides layout) {
                    // Outside Compact, each screen is centered at its maximum width (null: the whole width).
                    Box(maxWidth?.let { Modifier.fillMaxHeight().widthIn(max = it.dp).fillMaxWidth() } ?: Modifier.fillMaxSize()) {
                        when (screen) {
                            Screen.Settings -> SettingsScreen(
                                url,
                                token,
                                themeMode,
                                onThemeChange = { themePrefs.themeMode = it },
                                offer = offer,
                                onOfferChange = { offerPrefs.offer = it },
                                onBack = if (configured) ({ back(screen, settingsFrom)?.let { screen = it } }) else null,
                            ) { newUrl, newToken ->
                                store.baseUrl = newUrl
                                store.token = newToken
                                url = newUrl
                                token = newToken
                                if (newUrl.isNotBlank() && newToken.isNotBlank()) screen = settingsFrom
                            }
                            Screen.Devices -> {
                                val vm: MainViewModel = viewModel(
                                    key = "main:$url:$token",
                                    factory = MainViewModel.Factory(AgentApi(url, token), Clock.systemUTC()),
                                )
                                DevicesScreen(
                                    vm,
                                    onBack = { back(Screen.Devices, settingsFrom)?.let { screen = it }; Unit },
                                    onOpenSettings = ::openSettings,
                                )
                            }
                            Screen.Followed -> {
                                // VAO-76 : entités suivies par CET appareil (sélection stockée par l'agent).
                                val vm: EntityListViewModel = viewModel(
                                    key = "entities:$url:$token",
                                    factory = EntityListViewModel.Factory(AgentApi(url, token)),
                                )
                                val followedState by followedVm.state.collectAsStateWithLifecycle()
                                val entitiesState by vm.state.collectAsStateWithLifecycle()
                                LaunchedEffect(vm, entitiesOpening) { vm.loadForOpening(entitiesOpening, days = period) }
                                val data = entitiesState as? EntityListState.Data
                                SuivisScreen(
                                    rows = data?.rows.orEmpty(),
                                    devicesKnown = data?.devicesKnown ?: false,
                                    ids = followedState.ids ?: emptySet(),
                                    onOpenEntity = { openDetail(it, Screen.Followed) },
                                    onBrowseEntities = { go(Screen.Entities) },
                                    onBack = { back(Screen.Followed, settingsFrom)?.let { screen = it }; Unit },
                                )
                            }
                            Screen.Network -> NetworkScreen(
                                AgentApi(url, token),
                                onBack = { back(Screen.Network, settingsFrom)?.let { screen = it }; Unit },
                                onOpenSettings = ::openSettings,
                                initialMac = deepNetworkMac,
                            )
                            Screen.Home -> {
                                // Key on credentials so saving new settings rebuilds the ViewModel and its AgentApi.
                                val vm: MainViewModel = viewModel(
                                    key = "main:$url:$token",
                                    factory = MainViewModel.Factory(AgentApi(url, token), Clock.systemUTC()),
                                )
                                val statsVm: StatsViewModel = viewModel(
                                    key = "stats:$url:$token",
                                    factory = StatsViewModel.Factory(AgentApi(url, token)),
                                )
                                // Device names for the Tapo panel, only if the entity list was already loaded (no extra request).
                                val entitiesVm: EntityListViewModel = viewModel(
                                    key = "entities:$url:$token",
                                    factory = EntityListViewModel.Factory(AgentApi(url, token)),
                                )
                                val entitiesState by entitiesVm.state.collectAsStateWithLifecycle()
                                val followedState by followedVm.state.collectAsStateWithLifecycle()
                                // VAO-78 : la ligne Suivis ne compte que la sélection de cet appareil ; la liste
                                // d'entités est chargée ici pour connaître les états en ligne / hors ligne.
                                LaunchedEffect(entitiesVm, entitiesOpening, period) {
                                    entitiesVm.loadForOpening(entitiesOpening, days = period)
                                }
                                val suivis = suivisRowCounts(
                                    followedState.ids,
                                    (entitiesState as? EntityListState.Data)?.rows,
                                )
                                val unavailableEntities = (entitiesState as? EntityListState.Data)?.rows?.count { isUnavailable(it) }
                                val names = remember(entitiesState) {
                                    (entitiesState as? EntityListState.Data)?.rows
                                        ?.associate { it.entity.entityId to displayName(it.entity) }.orEmpty()
                                }
                                var networkCount by remember(url, token) { mutableStateOf<Int?>(null) }
                                LaunchedEffect(url, token) {
                                    networkCount = when (val r = AgentApi(url, token).network()) {
                                        is ApiResult.Ok -> r.value.takeIf { it.available }
                                            ?.let { onlineNetworkCounts(it.devices).total }
                                        else -> null
                                    }
                                }
                                HomeScreen(
                                    vm, statsVm, onOpenSettings = ::openSettings, onOpenEntities = { go(Screen.Entities) }, entityNames = names,
                                    onOpenStats = { go(Screen.Stats) },
                                    onOpenDevices = { go(Screen.Followed) },
                                    onOpenNetwork = { go(Screen.Network) },
                                    networkSummary = networkCount?.let { stringResource(R.string.home_network_count, it) },
                                    suivis = suivis,
                                    unavailableEntities = unavailableEntities,
                                )
                            }
                            Screen.Stats -> {
                                val statsVm: StatsViewModel = viewModel(
                                    key = "stats:$url:$token",
                                    factory = StatsViewModel.Factory(AgentApi(url, token)),
                                )
                                val statsState by statsVm.uiState.collectAsStateWithLifecycle()
                                // VAO-26: the shared period drives the refresh (tab opening and period changes).
                                LaunchedEffect(statsVm, period) { statsVm.refresh(period) }
                                // The agent caps `days` at what it keeps (keep_days) and says so in its answer:
                                // the selector follows the period really served instead of promising more.
                                LaunchedEffect(statsState) {
                                    val data = statsState as? StatsUiState.Data ?: return@LaunchedEffect
                                    if (data.period != period) return@LaunchedEffect
                                    val clamped = clampPeriod(period, data.components.days)
                                    if (clamped != period) period = clamped
                                }
                                // VAO-76 : groupe Appareils des statistiques limité à la sélection de cet appareil.
                                val entitiesVm: EntityListViewModel = viewModel(
                                    key = "entities:$url:$token",
                                    factory = EntityListViewModel.Factory(AgentApi(url, token)),
                                )
                                val entitiesState by entitiesVm.state.collectAsStateWithLifecycle()
                                val followedState by followedVm.state.collectAsStateWithLifecycle()
                                LaunchedEffect(entitiesVm, entitiesOpening) { entitiesVm.loadForOpening(entitiesOpening, days = period) }
                                val followedDeviceIds = remember(entitiesState, followedState.ids) {
                                    followedComponentIds(
                                        (entitiesState as? EntityListState.Data)?.rows.orEmpty(),
                                        followedState.ids ?: emptySet(),
                                    )
                                }
                                StatsScreen(
                                    statsState,
                                    period,
                                    onSelectPeriod = { period = it },
                                    onRefresh = { statsVm.refresh() },
                                    onOpenSettings = ::openSettings,
                                    onOpenEntity = { openDetail(it, Screen.Stats) },
                                    onSeeWatchAll = { go(Screen.Entities, EntityFilter.WithOutage) },
                                    offer = offer,
                                    scrollState = statsScroll,
                                    followedDeviceIds = followedDeviceIds,
                                )
                            }
                            Screen.Entities, Screen.Detail -> {
                                val vm: EntityListViewModel = viewModel(
                                    key = "entities:$url:$token",
                                    factory = EntityListViewModel.Factory(AgentApi(url, token)),
                                )
                                val entitiesState by vm.state.collectAsStateWithLifecycle()
                                // VAO-20: résumé du panneau vide, sur la liste affichée
                                // (puces + recherche du même VM), mémoïsé comme dans EntitiesScreen :
                                // remember sur les lignes extraites de l'état.
                                val pickFilter by vm.filter.collectAsStateWithLifecycle()
                                val pickQuery by vm.query.collectAsStateWithLifecycle()
                                val pickRows = (entitiesState as? EntityListState.Data)?.rows
                                val pickSummary = remember(pickRows, pickFilter, pickQuery) {
                                    pickRows?.let { pickEntitySummary(it, pickFilter, pickQuery) }
                                }
                                // Composed during Entities and Detail: the list position survives a Detail round trip,
                                // and starts at the top again when Entities is opened from another tab.
                                val listState = rememberLazyListState()
                                val row = (entitiesState as? EntityListState.Data)?.rows?.firstOrNull { it.entity.entityId == selectedId }
                                val e = row?.entity
                                val detailBack = { back(Screen.Detail, settingsFrom, detailFrom)?.let { screen = it }; Unit }
                                // inPane: right pane of the list (V3.3, Expanded), without the "Retour" arrow.
                                val detail: @Composable (Boolean) -> Unit = { inPane ->
                                    if (e != null) {
                                        val detailVm: EntityDetailViewModel = viewModel(
                                            key = "detail:$url:$token:${e.entityId}:$detailOpening",
                                            factory = EntityDetailViewModel.Factory(AgentApi(url, token), e, period),
                                        )
                                        EntityDetailScreen(
                                            detailVm, followedVm, down = isUnavailable(row),
                                            onOpenSettings = ::openSettings, onBack = detailBack,
                                            showBack = !inPane, period = period,
                                        )
                                    } else {
                                        // Opened from Statistics before the list was ever loaded: load it (same opening), then show.
                                        if (!inPane) LaunchedEffect(vm, entitiesOpening, period) { vm.loadForOpening(entitiesOpening, days = period) }
                                        DetailPlaceholder(entitiesState, onRetry = { vm.retry() }, onBack = if (inPane) null else detailBack)
                                    }
                                }
                                val list: @Composable () -> Unit = {
                                    EntitiesScreen(
                                        vm,
                                        entitiesOpening,
                                        period,
                                        listState,
                                        onOpenSettings = ::openSettings,
                                        onOpenEntity = { openDetail(it.entityId, Screen.Entities) },
                                        filterOnOpening = entitiesOpeningFilter,
                                        selectedId = paneSelection(layout, screen, detailFrom, selectedId),
                                    )
                                }
                                if (layout == AppLayout.Expanded && (screen == Screen.Entities || isListDetail(layout, screen, detailFrom))) {
                                    Row(Modifier.fillMaxSize()) {
                                        Box(Modifier.width(LIST_PANE_WIDTH_DP.dp).fillMaxHeight()) { list() }
                                        Box(Modifier.width(1.dp).fillMaxHeight().background(LocalAppColors.current.divider))
                                        Box(Modifier.weight(1f).fillMaxHeight()) {
                                            if (screen == Screen.Detail) {
                                                detail(true)
                                            } else {
                                                PickEntityPane(pickSummary) { vm.setFilter(EntityFilter.Unavailable) }
                                            }
                                        }
                                    }
                                } else if (screen == Screen.Detail) {
                                    detail(false)
                                } else {
                                    list()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Detail without its entity yet: a spinner while the list loads, "Entité introuvable" once the list is known
 * without it, or the list's error with "Réessayer".
 */
@Composable
private fun DetailPlaceholder(list: EntityListState, onRetry: () -> Unit, onBack: (() -> Unit)?) {
    val colors = LocalAppColors.current
    Column(Modifier.fillMaxSize().background(colors.background).statusBarsPadding()) {
        TopBar("", onBack = onBack)
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val error = when (list) {
                EntityListState.Loading -> null
                is EntityListState.Data -> stringResource(R.string.entity_not_found)
                EntityListState.Unauthorized -> stringResource(R.string.main_unauthorized)
                EntityListState.HaUnavailable -> stringResource(R.string.main_ha_unavailable)
                EntityListState.Unreachable -> stringResource(R.string.main_banner_unreachable)
            }
            if (error == null) {
                CircularProgressIndicator()
            } else {
                Text(error, color = colors.onSurface, fontSize = 22.sp)
                if (list !is EntityListState.Data) {
                    Button(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) {
                        Text(stringResource(R.string.entities_retry))
                    }
                }
            }
        }
    }
}

/**
 * V3.3, enrichi par VAO-20: right pane of Entities in Expanded while no entity is chosen. [summary] counts the
 * displayed list (chips + search); null while the list is not loaded, and then only the title is shown.
 * [onSeeUnavailable] checks the "Indisponibles" chip without a type chip.
 */
@Composable
private fun PickEntityPane(summary: PickSummary?, onSeeUnavailable: () -> Unit) {
    val colors = LocalAppColors.current
    Box(Modifier.fillMaxSize().background(colors.background).statusBarsPadding().padding(24.dp), Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(AppIcons.List, null, Modifier.size(48.dp), tint = colors.onSurfaceVariant)
            Text(
                stringResource(R.string.entities_pick),
                color = colors.onSurface,
                fontSize = 22.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            if (summary != null) {
                Text(
                    stringResource(R.string.entities_pick_summary, summary.filtered, summary.unavailable),
                    color = colors.onSurfaceVariant,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    textAlign = TextAlign.Center,
                )
                Button(onClick = onSeeUnavailable, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.entities_pick_show_unavailable))
                }
            }
        }
    }
}

@Composable
private fun AppBottomBar(current: Screen, onSelect: (Screen) -> Unit) {
    val colors = LocalAppColors.current
    Row(
        Modifier.fillMaxWidth().background(colors.navBar).navigationBarsPadding()
            .height(80.dp).selectableGroup().padding(start = 8.dp, end = 8.dp, top = 12.dp, bottom = 16.dp),
    ) {
        NavItem(AppIcons.Home, stringResource(R.string.tab_home), current == Screen.Home) { onSelect(Screen.Home) }
        NavItem(AppIcons.Chart, stringResource(R.string.tab_stats), current == Screen.Stats) { onSelect(Screen.Stats) }
        NavItem(AppIcons.List, stringResource(R.string.tab_entities), current == Screen.Entities) { onSelect(Screen.Entities) }
    }
}

/**
 * V3.3: navigation rail on the left (Medium and Expanded), same items as the bottom bar, top-aligned,
 * inside the system bars (status bar on top, display cutout or navigation bar on the start side).
 * VAO-106: the width follows [railWidthDp], so the rail widens at large font scales.
 */
@Composable
private fun AppNavRail(current: Screen, onSelect: (Screen) -> Unit) {
    val colors = LocalAppColors.current
    val fontScale = LocalDensity.current.fontScale
    Column(
        Modifier.fillMaxHeight().background(colors.navBar)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))
            .width(railWidthDp(fontScale).dp).selectableGroup().padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val item = Modifier.fillMaxWidth().heightIn(min = 56.dp)
        NavItem(AppIcons.Home, stringResource(R.string.tab_home), current == Screen.Home, item) { onSelect(Screen.Home) }
        NavItem(AppIcons.Chart, stringResource(R.string.tab_stats), current == Screen.Stats, item) { onSelect(Screen.Stats) }
        NavItem(AppIcons.List, stringResource(R.string.tab_entities), current == Screen.Entities, item) { onSelect(Screen.Entities) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) = NavItem(icon, label, active, Modifier.weight(1f), onClick)

@Composable
private fun NavItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    Column(
        modifier.selectable(selected = active, role = Role.Tab, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            Modifier.size(width = 64.dp, height = 32.dp).clip(RoundedCornerShape(16.dp))
                .background(if (active) colors.primaryContainer else androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant)
        }
        // V3.4 (R1, R4): one line, never cut in the middle of a word; the size goes down from 12 sp to 10 sp when
        // the label does not fit (system font 1.3 in bold on the tablet), then an ellipsis as a last resort.
        // At font scale 1.0 every label fits at 12 sp: the bottom bar of the phone is unchanged.
        Text(
            label,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            color = if (active) colors.onSurface else colors.onSurfaceVariant,
            fontSize = NAV_LABEL_MAX_SP.sp,
            lineHeight = 16.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(NAV_LABEL_MIN_SP.sp, NAV_LABEL_MAX_SP.sp, NAV_LABEL_STEP_SP.sp),
        )
    }
}

// V3.4 (R5): rail and bottom bar at font scale 1.3, light and dark; no label is cut in the middle of a word.
// VAO-106: at 1.3 the rail is 96 dp wide, the width that lets « Statistiques » fit.
@Preview(showBackground = true, fontScale = 1.3f)
@Composable
private fun NavRailLargeFontPreview() = Row {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) { Box(Modifier.height(320.dp)) { AppNavRail(Screen.Stats, onSelect = {}) } }
    }
}

// VAO-106 (R5): the rail at 1.0 (80 dp) beside 1.3 (96 dp): « Statistiques » is no longer cut.
@Preview(showBackground = true)
@Composable
private fun NavRailWidthPreview() = Row {
    val density = LocalDensity.current
    listOf(1.0f, 1.3f).forEach { scale ->
        CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
            AppTheme(ThemeMode.Light) { Box(Modifier.height(320.dp)) { AppNavRail(Screen.Stats, onSelect = {}) } }
        }
    }
}

@Preview(showBackground = true, fontScale = 1.3f, widthDp = 412)
@Composable
private fun BottomBarLargeFontPreview() = Column {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) { AppBottomBar(Screen.Stats, onSelect = {}) }
    }
}

// VAO-20 (R5): empty right pane at font scale 1.3, light and dark, with its counts and button.
@Preview(showBackground = true, fontScale = 1.3f, widthDp = 600, heightDp = 360)
@Composable
private fun PickEntityPanePreview() = Column {
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
        AppTheme(mode) { PickEntityPane(PickSummary(filtered = 186, unavailable = 3)) {} }
    }
}
