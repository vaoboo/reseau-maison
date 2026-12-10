package fr.maison.reseau

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VpnStateTest {
    @Test
    fun active_follows_probe() {
        assertTrue(VpnState { true }.active)
        assertFalse(VpnState { false }.active)
    }

    @Test
    fun probe_exception_gives_false() {
        assertFalse(VpnState { throw SecurityException("denied") }.active)
    }
}
