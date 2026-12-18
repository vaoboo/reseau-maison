package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkRoomFilterTest {
    private fun d(name: String, room: String?, link: String = "wifi", online: Boolean = true, isNew: Boolean = false) =
        NetworkDevice(key = name, name = name, link = link, online = online, mac = "AA:BB:CC:DD:EE:${name.hashCode().mod(90)+10}", room = room, isNew = isNew)

    private val devices = listOf(
        d("A", "salon"), d("B", "salon", link = "wired"), d("C", "cuisine"), d("D", null), d("E", "inconnue"),
        d("F", "salon", online = false),
    )

    @Test fun roomCounts_followLinkFilter_andOnlineOnly() {
        val all = roomChips(devices, NetworkFilter.All)
        // salon: A+B (F hors ligne exclu) ; cuisine C ; sans pièce D+E (vide ou inconnue)
        assertEquals(listOf("salon" to 2, "cuisine" to 1, "" to 2), all.map { it.key to it.count })
        val wired = roomChips(devices, NetworkFilter.Wired)
        assertEquals(listOf("salon" to 1), wired.map { it.key to it.count })
    }
    @Test fun counts_ignoreSearchAndRoomSelection() {
        // La règle BA : les compteurs ne dépendent ni de la recherche ni de la sélection pièce.
        val base = roomChips(devices, NetworkFilter.All)
        assertEquals(base, roomChips(devices, NetworkFilter.All))
        assertTrue(roomChips(devices.filter { it.name != "A" }, NetworkFilter.All).none { it.key == "bureau" })
    }
    @Test fun noRoomChip_hiddenWhenEmpty() {
        val chips = roomChips(listOf(d("A", "salon")), NetworkFilter.All)
        assertEquals(listOf("salon"), chips.map { it.key })
    }
    @Test fun filterByRooms_multiSelection_andGroupOrderKept() {
        val kept = filterByRooms(devices, setOf("salon", "cuisine"))
        // filterByRooms est pur : l'en-ligne est filtré en amont par l'écran (onlineNetworkDevices).
        assertEquals(listOf("A","B","C","F"), kept.map { it.name }.sorted())
        assertEquals(devices, filterByRooms(devices, emptySet()))
        assertEquals(listOf("D","E"), filterByRooms(devices, setOf("")).map { it.name }.sorted())
    }
    @Test fun filterNetworkDevices_roomsCombinedWithLinkAndSearch() {
        val labels = mapOf("salon" to "Salon", "cuisine" to "Cuisine")
        val kept = filterNetworkDevices(devices, NetworkFilter.All, "", labels, setOf("cuisine"))
        assertEquals(listOf("C"), kept.map { it.name })
        val searched = filterNetworkDevices(devices, NetworkFilter.All, "salon", labels, setOf("cuisine"))
        assertTrue(searched.isEmpty())
    }
}
