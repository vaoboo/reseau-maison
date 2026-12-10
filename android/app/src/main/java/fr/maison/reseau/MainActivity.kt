package fr.maison.reseau

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import fr.maison.reseau.ui.AppIcons
import fr.maison.reseau.ui.AppTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Clock

private enum class Screen { Main, Settings, Entities, EntityDetail, Stats }

// Saved as the enum name only; credentials never go into saved instance state.
private val ScreenSaver = Saver<Screen, String>(save = { it.name }, restore = { Screen.valueOf(it) })

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(applicationContext)
        val themePrefs = ThemePrefs.from(applicationContext)
        setContent {
            val themeMode by themePrefs.mode.collectAsStateWithLifecycle()
            AppTheme(themeMode) {
                var url by remember { mutableStateOf(store.baseUrl) }
                var token by remember { mutableStateOf(store.token) }
                var screen by rememberSaveable(stateSaver = ScreenSaver) {
                    mutableStateOf(if (url.isBlank() || token.isBlank()) Screen.Settings else Screen.Main)
                }
                // Bumped each time the list is opened from the main screen: the list reloads once per
                // opening, and survives rotation because both this counter and the ViewModel survive.
                var entitiesOpening by rememberSaveable { mutableIntStateOf(0) }
                var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
                var detailOpening by rememberSaveable { mutableIntStateOf(0) }
                val configured = url.isNotBlank() && token.isNotBlank()
                BackHandler(enabled = screen != Screen.Main && configured) {
                    screen = if (screen == Screen.EntityDetail) Screen.Entities else Screen.Main
                }
                val showBar = configured && (screen == Screen.Main || screen == Screen.Stats ||
                    screen == Screen.Entities)
                Scaffold(
                    bottomBar = {
                        if (showBar) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = screen == Screen.Main,
                                    onClick = { screen = Screen.Main },
                                    icon = { Icon(AppIcons.Home, null) },
                                    label = { Text(stringResource(R.string.tab_home)) },
                                )
                                NavigationBarItem(
                                    selected = screen == Screen.Stats,
                                    onClick = { screen = Screen.Stats },
                                    icon = { Icon(AppIcons.Chart, null) },
                                    label = { Text(stringResource(R.string.tab_stats)) },
                                )
                                NavigationBarItem(
                                    selected = screen == Screen.Entities,
                                    onClick = {
                                        if (screen != Screen.Entities) entitiesOpening++
                                        screen = Screen.Entities
                                    },
                                    icon = { Icon(AppIcons.List, null) },
                                    label = { Text(stringResource(R.string.tab_entities)) },
                                )
                            }
                        }
                    },
                ) { outerPadding ->
                    // Inner screens bring their own top bars and insets: only the bottom bar offset is applied here,
                    // and consumed so inner Scaffolds do not add the bottom inset a second time.
                    val bottom = outerPadding.calculateBottomPadding()
                    Box(Modifier.fillMaxSize().padding(bottom = bottom).consumeWindowInsets(PaddingValues(bottom = bottom))) {
                        when (screen) {
                            Screen.Settings -> SettingsScreen(url, token) { newUrl, newToken ->
                                store.baseUrl = newUrl
                                store.token = newToken
                                url = newUrl
                                token = newToken
                                if (newUrl.isNotBlank() && newToken.isNotBlank()) screen = Screen.Main
                            }
                            Screen.Main -> {
                                // Key on credentials so saving new settings rebuilds the ViewModel and its AgentApi.
                                val vm: MainViewModel = viewModel(
                                    key = "main:$url:$token",
                                    factory = MainViewModel.Factory(AgentApi(url, token), Clock.systemUTC()),
                                )
                                val statsVm: StatsViewModel = viewModel(
                                    key = "stats:$url:$token",
                                    factory = StatsViewModel.Factory(AgentApi(url, token)),
                                )
                                MainScreen(
                                    vm,
                                    statsVm,
                                    onOpenSettings = { screen = Screen.Settings },
                                    onOpenEntities = {
                                        entitiesOpening++
                                        screen = Screen.Entities
                                    },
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
                                    onRetry = { statsVm.refresh() },
                                    onOpenSettings = { screen = Screen.Settings },
                                )
                            }
                            Screen.Entities, Screen.EntityDetail -> {
                                val vm: EntityListViewModel = viewModel(
                                    key = "entities:$url:$token",
                                    factory = EntityListViewModel.Factory(AgentApi(url, token)),
                                )
                                val listState by vm.state.collectAsStateWithLifecycle()
                                val row = (listState as? EntityListState.Data)?.rows?.firstOrNull { it.entity.entityId == selectedId }
                                val e = row?.entity
                                if (screen == Screen.EntityDetail && e != null) {
                                    val detailVm: EntityDetailViewModel = viewModel(
                                        key = "detail:$url:$token:${e.entityId}:$detailOpening",
                                        factory = EntityDetailViewModel.Factory(AgentApi(url, token), e),
                                    )
                                    EntityDetailScreen(detailVm, down = row != null && isUnavailable(row)) { screen = Screen.Entities }
                                } else {
                                    EntityListScreen(
                                        vm,
                                        entitiesOpening,
                                        onBack = { screen = Screen.Main },
                                        onOpenEntity = { selectedId = it.entityId; detailOpening++; screen = Screen.EntityDetail },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
