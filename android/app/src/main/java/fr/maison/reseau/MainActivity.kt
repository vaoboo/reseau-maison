package fr.maison.reseau

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.Clock

private enum class Screen { Main, Settings, Entities }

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
                BackHandler(enabled = screen != Screen.Main && !(url.isBlank() || token.isBlank())) {
                    screen = Screen.Main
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
                            onOpenEntities = { screen = Screen.Entities },
                        )
                    }
                    Screen.Entities -> EntitiesPlaceholder { screen = Screen.Main }
                }
            }
        }
    }
}

// Replaced by EntityListScreen in Task 8.
@Composable
private fun EntitiesPlaceholder(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.main_back)) }
        Text(stringResource(R.string.entities_placeholder_title))
    }
}
