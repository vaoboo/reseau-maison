package fr.maison.reseau

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.maison.reseau.ui.AppTheme
import fr.maison.reseau.ui.MainNav

/** Demande de deep link (VAO-95) : [seq] distingue un renvoi à chaud d'une première lecture. */
data class DeepRequest(val target: DeepTarget, val seq: Int)

class MainActivity : ComponentActivity() {
    private var deepRequest by mutableStateOf<DeepRequest?>(null)
    private var seq = 0

    private fun readDeepIntent(intent: Intent?) {
        val target = parseDeepLink(intent?.dataString)
            ?: deepTargetFromExtras(intent?.getStringExtra(NotificationPoster.EXTRA_ENTITY_ID), intent?.getStringExtra(NotificationPoster.EXTRA_MAC))
            ?: return
        seq++
        deepRequest = DeepRequest(target, seq)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readDeepIntent(intent)
        val store = SettingsStore(applicationContext)
        val themePrefs = ThemePrefs.from(applicationContext)
        val offerPrefs = OfferPrefs.from(applicationContext)
        setContent {
            val themeMode by themePrefs.mode.collectAsStateWithLifecycle()
            val deep = deepRequest
            AppTheme(themeMode) { MainNav(store, themePrefs, offerPrefs, deepTarget = deep) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readDeepIntent(intent)
    }
}
