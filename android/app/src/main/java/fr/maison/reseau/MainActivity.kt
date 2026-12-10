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
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Clock

private enum class Screen { Main, Settings, Entities, EntityDetail }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(applicationContext)
        setContent {
            MaterialTheme {
                var url by remember { mutableStateOf(store.baseUrl) }
                var token by remember { mutableStateOf(store.token) }
                var screen by remember {
                    mutableStateOf(if (url.isBlank() || token.isBlank()) Screen.Settings else Screen.Main)
                }
                // Bumped each time the list is opened from the main screen, so it reloads once per opening.
                var entitiesOpening by remember { mutableIntStateOf(0) }
                var selected by remember { mutableStateOf<Entity?>(null) }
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
                            key = "entities:$url:$token:$entitiesOpening",
                            factory = EntityListViewModel.Factory(AgentApi(url, token)),
                        )
                        val e = selected
                        if (screen == Screen.EntityDetail && e != null) {
                            EntityDetailScreen(e) { screen = Screen.Entities }
                        } else {
                            EntityListScreen(
                                vm,
                                onBack = { screen = Screen.Main },
                                onOpenEntity = { selected = it; screen = Screen.EntityDetail },
                            )
                        }
                    }
                }
            }
        }
    }
}
