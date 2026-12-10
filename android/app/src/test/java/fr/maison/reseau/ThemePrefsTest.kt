package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemePrefsTest {
    private class FakeStore : StringStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) { map[key] = value }
    }

    @Test fun defaultIsSystem() {
        assertEquals(ThemeMode.System, ThemePrefs(FakeStore()).themeMode)
    }

    @Test fun writeDarkThenReadGivesDark() {
        val store = FakeStore()
        ThemePrefs(store).themeMode = ThemeMode.Dark
        assertEquals("dark", store.map["theme_mode"])
        assertEquals(ThemeMode.Dark, ThemePrefs(store).themeMode)
    }

    @Test fun unknownValueGivesSystem() {
        val store = FakeStore().apply { put("theme_mode", "sepia") }
        assertEquals(ThemeMode.System, ThemePrefs(store).themeMode)
    }
}
