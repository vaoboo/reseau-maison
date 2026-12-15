package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkModelTest {
    private fun device(
        name: String, link: String = "wifi", online: Boolean = true,
        isNew: Boolean = false, unknown: Boolean = false, availability: Int = 100,
    ) = NetworkDevice(
        key = name, name = name, vendor = null, link = link, online = online,
        unknown = unknown, isNew = isNew, availability60 = availability,
    )

    @Test
    fun sortPutsNewFirst_thenOffline_thenName() {
        val devices = listOf(
            device("Zebra"), device("Alpha", online = false),
            device("Nouveau", isNew = true), device("Beta"),
        )
        assertEquals(
            listOf("Nouveau", "Alpha", "Beta", "Zebra"),
            sortNetworkDevices(devices).map { it.name },
        )
    }

    @Test
    fun filtersByChip() {
        val devices = listOf(
            device("A", link = "wired"), device("B", link = "wifi"),
            device("C", isNew = true), device("D", online = false),
        )
        assertEquals(listOf("A"), sortNetworkDevices(devices, NetworkFilter.Wired).map { it.name })
        assertEquals(listOf("C", "D", "B"), sortNetworkDevices(devices, NetworkFilter.Wifi).map { it.name })
        assertEquals(listOf("C"), sortNetworkDevices(devices, NetworkFilter.New).map { it.name })
    }

    @Test
    fun displayNameNeverFallsBackToAnAddress() {
        assertEquals("Appareil inconnu", networkDisplayName(device("", unknown = true), "Appareil inconnu"))
        assertEquals("Sonos Cuisine", networkDisplayName(device("Sonos Cuisine"), "Appareil inconnu"))
    }

    @Test
    fun countsComeFromTheResponse() {
        val r = NetworkResponse(
            available = true, error = null, polledAt = null,
            counts = NetworkCounts(total = 4, wired = 1, wifi = 3, new = 1, unknown = 0, silent = 1),
            devices = listOf(device("A")),
        )
        assertEquals(4, r.counts.total)
        assertFalse(r.devices.first().isNew)
        assertTrue(r.available)
    }
}
