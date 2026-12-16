package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-67: the network search filters the inventory on the displayed name and the vendor. */
class NetworkSearchTest {
    private fun device(
        name: String, vendor: String? = null, link: String = "wifi",
        online: Boolean = true, isNew: Boolean = false,
    ) = NetworkDevice(
        key = name, name = name, vendor = vendor, link = link, online = online,
        unknown = false, isNew = isNew, availability60 = 100,
    )

    private val devices = listOf(
        device("Télévision Salon", vendor = "Samsung"),
        device("Enceinte Cuisine", vendor = "Sonos"),
        device("Passerelle Maison", vendor = "Free", link = "wired"),
        device("Nouveau Détecteur", vendor = "Espressif", isNew = true),
    )

    private fun names(result: List<NetworkDevice>): List<String> = result.map { it.name }

    @Test
    fun emptyQueryReturnsTheWholeSortedList() {
        assertEquals(
            listOf("Nouveau Détecteur", "Enceinte Cuisine", "Passerelle Maison", "Télévision Salon"),
            names(filterNetworkDevices(devices, NetworkFilter.All, "")),
        )
    }

    @Test
    fun blankQueryReturnsTheWholeSortedList() {
        assertEquals(
            listOf("Nouveau Détecteur", "Enceinte Cuisine", "Passerelle Maison", "Télévision Salon"),
            names(filterNetworkDevices(devices, NetworkFilter.All, "   ")),
        )
    }

    @Test
    fun partialNameMatchKeepsOnlyMatchingDevices() {
        assertEquals(listOf("Enceinte Cuisine"), names(filterNetworkDevices(devices, NetworkFilter.All, "cuis")))
    }

    @Test
    fun nameMatchIgnoresCase() {
        assertEquals(listOf("Télévision Salon"), names(filterNetworkDevices(devices, NetworkFilter.All, "TELEVISION")))
    }

    @Test
    fun nameMatchIgnoresAccents() {
        assertEquals(listOf("Télévision Salon"), names(filterNetworkDevices(devices, NetworkFilter.All, "television")))
        assertEquals(listOf("Nouveau Détecteur"), names(filterNetworkDevices(devices, NetworkFilter.All, "détecteur")))
        assertEquals(listOf("Nouveau Détecteur"), names(filterNetworkDevices(devices, NetworkFilter.All, "detecteur")))
    }

    @Test
    fun vendorMatchIgnoresCaseAndAccents() {
        assertEquals(listOf("Enceinte Cuisine"), names(filterNetworkDevices(devices, NetworkFilter.All, "sonos")))
        assertEquals(listOf("Télévision Salon"), names(filterNetworkDevices(devices, NetworkFilter.All, "SAMSUNG")))
        assertEquals(listOf("Passerelle Maison"), names(filterNetworkDevices(devices, NetworkFilter.All, "free")))
    }

    @Test
    fun queryIsTrimmedBeforeMatching() {
        assertEquals(listOf("Enceinte Cuisine"), names(filterNetworkDevices(devices, NetworkFilter.All, "  cuisine  ")))
    }

    @Test
    fun noMatchReturnsAnEmptyList() {
        assertEquals(emptyList<String>(), names(filterNetworkDevices(devices, NetworkFilter.All, "zzzzz")))
    }

    @Test
    fun searchCombinesWithTheActiveChip() {
        // "sonos" is a wifi device: nothing wired matches, the wifi chip keeps it.
        assertEquals(emptyList<String>(), names(filterNetworkDevices(devices, NetworkFilter.Wired, "sonos")))
        assertEquals(listOf("Enceinte Cuisine"), names(filterNetworkDevices(devices, NetworkFilter.Wifi, "sonos")))
        // "détecteur" is new: the New chip keeps it, the wired chip drops it.
        assertEquals(listOf("Nouveau Détecteur"), names(filterNetworkDevices(devices, NetworkFilter.New, "detecteur")))
        assertEquals(emptyList<String>(), names(filterNetworkDevices(devices, NetworkFilter.Wired, "detecteur")))
    }
}
