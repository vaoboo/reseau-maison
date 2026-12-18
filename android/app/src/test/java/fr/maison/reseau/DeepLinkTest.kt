package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkTest {
    @Test fun entityUri_plainAndEncoded() {
        assertEquals(DeepTarget.Entity("sensor.temperature_salon"), parseDeepLink("caia://entity/sensor.temperature_salon"))
        assertEquals(DeepTarget.Entity("sensor.temperature salon"), parseDeepLink("caia://entity/sensor.temperature%20salon"))
    }
    @Test fun reseauUri_rawColonsAndEncoded() {
        assertEquals(DeepTarget.Network("AA:BB:CC:DD:EE:01"), parseDeepLink("caia://reseau/AA:BB:CC:DD:EE:01"))
        assertEquals(DeepTarget.Network("AA:BB:CC:DD:EE:01"), parseDeepLink("caia://reseau/aa%3Abb%3Acc%3Add%3Aee%3A01"))
        assertEquals(DeepTarget.Network("AA:BB:CC:DD:EE:01"), parseDeepLink("caia://reseau/AA-BB-CC-DD-EE-01"))
    }
    @Test fun invalidTargets_null() {
        assertNull(parseDeepLink(null)); assertNull(parseDeepLink(""))
        assertNull(parseDeepLink("caia://entity/")); assertNull(parseDeepLink("caia://unknown/x"))
        assertNull(parseDeepLink("caia://reseau/pasune mac"))
        assertNull(parseDeepLink("caia://reseau/AA:BB:CC"))
        assertNull(parseDeepLink("https://example.invalid/entity/sensor.x"))
        assertNull(parseDeepLink("caia://entity/sensor.x/extra/step"))
    }
    @Test fun extras_priorityEntityThenMac() {
        assertEquals(DeepTarget.Entity("light.a"), deepTargetFromExtras("light.a", null))
        assertEquals(DeepTarget.Network("AA:BB:CC:DD:EE:01"), deepTargetFromExtras(null, "aa:bb:cc:dd:ee:01"))
        assertNull(deepTargetFromExtras(" ", "invalid"))
        assertNull(deepTargetFromExtras(null, null))
    }
    @Test fun origin_coldHome_warmCurrentExceptDetailSettings() {
        assertEquals(fr.maison.reseau.ui.Screen.Home, fr.maison.reseau.ui.deepLinkOrigin(true, fr.maison.reseau.ui.Screen.Stats))
        assertEquals(fr.maison.reseau.ui.Screen.Stats, fr.maison.reseau.ui.deepLinkOrigin(false, fr.maison.reseau.ui.Screen.Stats))
        assertEquals(fr.maison.reseau.ui.Screen.Home, fr.maison.reseau.ui.deepLinkOrigin(false, fr.maison.reseau.ui.Screen.Detail))
        assertEquals(fr.maison.reseau.ui.Screen.Home, fr.maison.reseau.ui.deepLinkOrigin(false, fr.maison.reseau.ui.Screen.Settings))
    }
    @Test fun uriBuilder_roundTrip() {
        assertEquals("caia://entity/sensor.x_y", deepLinkUri(DeepTarget.Entity("sensor.x_y")))
        assertEquals(DeepTarget.Network("AA:BB:CC:DD:EE:01"), parseDeepLink(deepLinkUri(DeepTarget.Network("AA:BB:CC:DD:EE:01"))))
    }
}
