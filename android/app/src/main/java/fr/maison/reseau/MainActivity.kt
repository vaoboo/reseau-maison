package fr.maison.reseau

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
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

private enum class Screen { Main, Settings, Entities, EntityDetail }

// Saved as the enum name only; credentials never go into saved instance state.
private val ScreenSaver = Saver<Screen, String>(save = { it.name }, restore = { Screen.valueOf(it) })

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(applicationContext)
        setContent {
            MaterialTheme {
                var url by remember { mutableStateOf(store.baseUrl) }
                var token by remember { mutableStateOf(store.token) }
                var screen by rememberSaveable(stateSaver = ScreenSaver) {
                    mutableStateOf(if (url.isBlank() || token.isBlank()) Screen.Settings else Screen.Main)
                }
                // Bumped each time the list is opened from the main screen: the list reloads once per
                // opening, and survives rotation because both this counter and the ViewModel survive.
                var entitiesOpening by rememberSaveable { mutableIntStateOf(0) }
                var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
                BackHandler(enabled = screen != Screen.Main && !(url.isBlank() || token.isBlank())) {
                    screen = if (screen == Screen.EntityDetail) Screen.Entities else Screen.Main
                }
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
                        MainScreen(
                            vm,
                            onOpenSettings = { screen = Screen.Settings },
                            onOpenEntities = {
                                entitiesOpening++
                                screen = Screen.Entities
                            },
                        )
                    }
                    Screen.Entities, Screen.EntityDetail -> {
                        val vm: EntityListViewModel = viewModel(
                            key = "entities:$url:$token",
                            factory = EntityListViewModel.Factory(AgentApi(url, token)),
                        )
                        val listState by vm.state.collectAsStateWithLifecycle()
                        val e = (listState as? EntityListState.Data)?.entities?.firstOrNull { it.entityId == selectedId }
                        if (screen == Screen.EntityDetail && e != null) {
                            EntityDetailScreen(e) { screen = Screen.Entities }
                        } else {
                            EntityListScreen(
                                vm,
                                entitiesOpening,
                                onBack = { screen = Screen.Main },
                                onOpenEntity = { selectedId = it.entityId; screen = Screen.EntityDetail },
                            )
                        }
                    }
                }
            }
        }
    }
}
