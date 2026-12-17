package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceIdPrefsTest {
    private class Mem : StringStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun put(key: String, value: String) {
            map[key] = value
        }
    }

    @Test
    fun id_is_generated_once_and_stable() {
        val mem = Mem()
        val first = DeviceIdPrefs(mem).id()
        assertTrue(first.isNotBlank())
        assertEquals(first, DeviceIdPrefs(mem).id()) // même store : même identifiant
        assertEquals(first, mem.map[DeviceIdPrefs.KEY])
    }

    @Test
    fun two_devices_get_different_ids() {
        assertNotEquals(DeviceIdPrefs(Mem()).id(), DeviceIdPrefs(Mem()).id())
    }

    @Test
    fun blank_stored_value_is_regenerated() {
        val mem = Mem()
        mem.map[DeviceIdPrefs.KEY] = "  "
        assertTrue(DeviceIdPrefs(mem).id().isNotBlank())
    }
}
