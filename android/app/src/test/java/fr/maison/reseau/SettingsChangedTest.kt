package fr.maison.reseau

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsChangedTest {
    @Test
    fun nothing_changed_when_both_match() {
        assertFalse(settingsChanged("http://a", "tok", "http://a", "tok"))
    }

    @Test
    fun address_or_token_change_is_detected() {
        assertTrue(settingsChanged("http://b", "tok", "http://a", "tok"))
        assertTrue(settingsChanged("http://a", "autre", "http://a", "tok"))
    }

    @Test
    fun trimming_does_not_count_as_a_change() {
        assertFalse(settingsChanged(" http://a ", "tok ", "http://a", "tok"))
    }
}
