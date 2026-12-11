package fr.maison.reseau

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.ui.AppTheme
import fr.maison.reseau.ui.MainNav

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(applicationContext)
        val themePrefs = ThemePrefs.from(applicationContext)
        val offerPrefs = OfferPrefs.from(applicationContext)
        setContent {
            val themeMode by themePrefs.mode.collectAsStateWithLifecycle()
            AppTheme(themeMode) { MainNav(store, themePrefs, offerPrefs) }
        }
    }
}
