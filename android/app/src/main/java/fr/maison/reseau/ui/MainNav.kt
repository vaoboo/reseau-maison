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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import fr.maison.reseau.AgentApi
import fr.maison.reseau.EntityDetailViewModel
import fr.maison.reseau.EntityListState
import fr.maison.reseau.EntityListViewModel
import fr.maison.reseau.MainViewModel
import fr.maison.reseau.R
import fr.maison.reseau.SettingsStore
import fr.maison.reseau.StatsViewModel
import fr.maison.reseau.ThemePrefs
import fr.maison.reseau.displayName
import fr.maison.reseau.isUnavailable
import java.time.Clock

enum class Screen { Home, Stats, Entities, Detail, Settings }

/** System Back target from [screen]; [settingsFrom] is where Settings was opened from. Null: leave the app. */
fun back(screen: Screen, settingsFrom: Screen): Screen? = when (screen) {
    Screen.Home -> null
    Screen.Detail -> Screen.Entities
    Screen.Settings -> settingsFrom
    Screen.Stats, Screen.Entities -> Screen.Home
}

// Saved as the enum name only; credentials never go into saved instance state.
private val ScreenSaver = Saver<Screen, String>(save = { it.name }, restore = { Screen.valueOf(it) })

@Composable
fun MainNav(store: SettingsStore, themePrefs: ThemePrefs) {
    val themeMode by themePrefs.mode.collectAsStateWithLifecycle()
    var url by remember { mutableStateOf(store.baseUrl) }
    var token by remember { mutableStateOf(store.token) }
    var screen by rememberSaveable(stateSaver = ScreenSaver) {
        mutableStateOf(if (url.isBlank() || token.isBlank()) Screen.Settings else Screen.Home)
    }
    var settingsFrom by rememberSaveable(stateSaver = ScreenSaver) { mutableStateOf(Screen.Home) }
    // Bumped each time the list is opened: it reloads once per opening and survives rotation.
    var entitiesOpening by rememberSaveable { mutableIntStateOf(0) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailOpening by rememberSaveable { mutableIntStateOf(0) }
    val configured = url.isNotBlank() && token.isNotBlank()

    fun go(target: Screen) {
        if (target == Screen.Entities && screen != Screen.Entities && screen != Screen.Detail) entitiesOpening++
        screen = target
    }
    fun openSettings() {
        settingsFrom = if (screen == Screen.Settings) settingsFrom else screen
        screen = Screen.Settings
    }

    BackHandler(enabled = configured && screen != Screen.Home) {
        back(screen, settingsFrom)?.let { screen = it }
    }
    val showBar = configured && (screen == Screen.Home || screen == Screen.Stats || screen == Screen.Entities)
    Scaffold(
        bottomBar = { if (showBar) AppBottomBar(screen, onSelect = ::go) },
    ) { outerPadding ->
        // Inner screens bring their own top bars and insets: only the bottom bar offset is applied here.
        val bottom = outerPadding.calculateBottomPadding()
        Box(Modifier.fillMaxSize().padding(bottom = bottom).consumeWindowInsets(PaddingValues(bottom = bottom))) {
            when (screen) {
                Screen.Settings -> SettingsScreen(
                    url,
                    token,
                    themeMode,
                    onThemeChange = { themePrefs.themeMode = it },
                    onBack = if (configured) ({ back(screen, settingsFrom)?.let { screen = it } }) else null,
                ) { newUrl, newToken ->
                    store.baseUrl = newUrl
                    store.token = newToken
                    url = newUrl
                    token = newToken
                    if (newUrl.isNotBlank() && newToken.isNotBlank()) screen = settingsFrom
                }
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
                    val names = remember(entitiesState) {
                        (entitiesState as? EntityListState.Data)?.rows
                            ?.associate { it.entity.entityId to displayName(it.entity) }.orEmpty()
                    }
                    HomeScreen(
                        vm, statsVm, onOpenSettings = ::openSettings, onOpenEntities = { go(Screen.Entities) }, entityNames = names,
                    )
                }
                Screen.Stats -> {
                    val statsVm: StatsViewModel = viewModel(
                        key = "stats:$url:$token",
                        factory = StatsViewModel.Factory(AgentApi(url, token)),
                    )
                    val statsState by statsVm.uiState.collectAsStateWithLifecycle()
                    val period by statsVm.selectedPeriod.collectAsStateWithLifecycle()
                    LaunchedEffect(statsVm) { statsVm.refresh() }  // tab opening; period change refreshes itself
                    StatsScreen(
                        statsState,
                        period,
                        onSelectPeriod = { statsVm.selectPeriod(it) },
                        onRefresh = { statsVm.refresh() },
                        onOpenSettings = ::openSettings,
                    )
                }
                Screen.Entities, Screen.Detail -> {
                    val vm: EntityListViewModel = viewModel(
                        key = "entities:$url:$token",
                        factory = EntityListViewModel.Factory(AgentApi(url, token)),
                    )
                    val entitiesState by vm.state.collectAsStateWithLifecycle()
                    // Composed during Entities and Detail: the list position survives a Detail round trip,
                    // and starts at the top again when Entities is opened from another tab.
                    val listState = rememberLazyListState()
                    val row = (entitiesState as? EntityListState.Data)?.rows?.firstOrNull { it.entity.entityId == selectedId }
                    val e = row?.entity
                    if (screen == Screen.Detail && e != null) {
                        val detailVm: EntityDetailViewModel = viewModel(
                            key = "detail:$url:$token:${e.entityId}:$detailOpening",
                            factory = EntityDetailViewModel.Factory(AgentApi(url, token), e),
                        )
                        EntityDetailScreen(detailVm, down = isUnavailable(row), onOpenSettings = ::openSettings) { screen = Screen.Entities }
                    } else {
                        EntitiesScreen(
                            vm,
                            entitiesOpening,
                            listState,
                            onOpenSettings = ::openSettings,
                            onOpenEntity = { selectedId = it.entityId; detailOpening++; screen = Screen.Detail },
                        )
                    }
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

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItem(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalAppColors.current
    Column(
        Modifier.weight(1f).selectable(selected = active, role = Role.Tab, onClick = onClick),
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
        Text(
            label,
            color = if (active) colors.onSurface else colors.onSurfaceVariant,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
        )
    }
}
