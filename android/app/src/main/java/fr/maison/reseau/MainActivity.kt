package fr.maison.reseau

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val store = SettingsStore(applicationContext)
        setContent {
            MaterialTheme {
                SettingsScreen(store.baseUrl, store.token) { url, token ->
                    store.baseUrl = url
                    store.token = token
                }
            }
        }
    }
}
