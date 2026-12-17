package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-91 : un profil enregistré s'applique à l'inventaire avant comptage, filtre et regroupement par pièce. */
class NetworkProfileListRefreshTest {
    private val mac = "AA:BB:CC:DD:EE:01"

    private fun device(room: String?) =
        NetworkDevice(key = mac, name = "Tapo-Cam", link = "wifi", online = true, mac = mac, room = room)

    @Test
    fun a_saved_profile_moves_the_device_to_its_new_group() {
        val profile = NetworkProfile(mac, room = null)
        val groups = groupNetworkDevices(listOf(device("salon")).withProfiles(mapOf(mac to profile)))
        assertEquals(listOf(NETWORK_NO_ROOM), groups.map { it.key })
    }

    @Test
    fun a_saved_profile_is_visible_to_the_room_search() {
        val profile = NetworkProfile(mac, room = "jardin")
        val labels = mapOf("jardin" to "Jardin")
        val found = filterNetworkDevices(
            listOf(device(null)).withProfiles(mapOf(mac to profile)), NetworkFilter.All, "jardin", labels,
        )
        assertEquals(1, found.size)
    }

    @Test
    fun a_device_without_a_saved_profile_is_kept_as_is() {
        val d = device("salon")
        assertEquals(listOf(d), listOf(d).withProfiles(emptyMap()))
    }
}
