package fr.maison.reseau

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val value: String) {
    System("system"), Light("light"), Dark("dark");

    companion object {
        // Unknown or missing values fall back to System.
        fun parse(raw: String?): ThemeMode = entries.firstOrNull { it.value == raw } ?: System
    }
}

/** Minimal key-value seam so the preference logic is testable without Android. */
interface StringStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

class ThemePrefs(private val store: StringStore) {
    private val _mode = MutableStateFlow(read())
    val mode: StateFlow<ThemeMode> = _mode

    var themeMode: ThemeMode
        get() = read()
        set(value) {
            store.put(KEY, value.value)
            _mode.value = value
        }

    private fun read(): ThemeMode = ThemeMode.parse(store.get(KEY))

    companion object {
        const val KEY = "theme_mode"

        fun from(context: Context): ThemePrefs = ThemePrefs(sharedStore(context))

        /** The display preferences file (theme, Freebox offer); never the agent address or token. */
        fun sharedStore(context: Context): StringStore {
            val prefs = context.getSharedPreferences("reseau_theme", Context.MODE_PRIVATE)
            return object : StringStore {
                override fun get(key: String) = prefs.getString(key, null)
                override fun put(key: String, value: String) = prefs.edit().putString(key, value).apply()
            }
        }
    }
}
