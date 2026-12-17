package fr.maison.reseau

import androidx.compose.ui.text.font.FontFamily
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** VAO-90 : champs de personnalisation du modèle Réseau et fonctions pures (nom, lien, groupes, recherche). */
class NetworkProfileModelTest {
    private fun device(
        name: String = "Tapo-Cam-jardin", link: String = "wifi", ip: String? = null,
        customName: String? = null, icon: String? = null, room: String? = null,
        customLink: String? = null, isNew: Boolean = false, mac: String? = "AA:BB:CC:DD:EE:01",
    ) = NetworkDevice(key = name, name = name, link = link, online = true, ip = ip, mac = mac,
        customName = customName, icon = icon, room = room, customLink = customLink, isNew = isNew)

    @Test fun custom_name_wins_but_the_original_stays_in_the_model() {
        val d = device(customName = "Caméra Jardin")
        assertEquals("Caméra Jardin", networkDisplayName(d, "Appareil inconnu"))
        assertEquals("Tapo-Cam-jardin", d.name)
    }

    @Test fun effective_link_prefers_the_custom_one_and_other_is_neither_wired_nor_wifi() {
        assertEquals("wired", effectiveLink(device(customLink = "wired")))
        val counts = onlineNetworkCounts(listOf(device(customLink = "other"), device(customLink = "wired")))
        assertEquals(1, counts.wired); assertEquals(0, counts.wifi)
    }

    @Test fun search_matches_ip_room_and_original_name() {
        val d = device(ip = "192.0.2.42", room = "salle_a_manger", customName = "Caméra")
        val rooms = mapOf("salle_a_manger" to "Salle à manger")
        assertEquals(listOf("Caméra"), filterNetworkDevices(listOf(d), NetworkFilter.All, "192.0.2.42").map { it.customName })
        assertEquals(1, filterNetworkDevices(listOf(d), NetworkFilter.All, "salle a manger", rooms).size)
        assertEquals(1, filterNetworkDevices(listOf(d), NetworkFilter.All, "tapo-cam").size)  // nom d'origine
    }

    @Test fun groups_put_new_first_then_rooms_sorted_then_no_room() {
        val devices = listOf(device(room = "salon"), device(isNew = true), device(room = "garage"), device())
        assertEquals(listOf("new", "garage", "salon", ""), groupNetworkDevices(devices).map { it.key })
        assertEquals(listOf("garage", "salon", ""),
            groupNetworkDevices(devices.map { it.copy(isNew = false) }).map { it.key })
    }

    @Test fun unknown_room_key_falls_back_to_no_room_without_erasing_it() {
        val d = device(room = "salle_jeux")
        assertNull(knownRoom(d.room))
        assertEquals("salle_jeux", d.room)
        assertEquals(listOf(""), groupNetworkDevices(listOf(d)).map { it.key })
    }

    @Test fun subtitle_without_ip_is_the_link_alone() {
        assertEquals("Wi-Fi", networkSubtitle(device(ip = null), "Wi-Fi").text)
        assertEquals("192.0.2.42 · Wi-Fi", networkSubtitle(device(ip = "192.0.2.42"), "Wi-Fi").text)
        assertEquals(FontFamily.Monospace,
            networkSubtitle(device(ip = "192.0.2.42"), "Wi-Fi").spanStyles.single().item.fontFamily)
    }

    @Test fun mac_falls_back_to_the_component() {
        assertEquals("AA:BB:CC:DD:EE:01", networkMac(device()))
        assertEquals("AA:BB:CC:DD:EE:02", networkMac(device(mac = null).copy(component = "net:AA:BB:CC:DD:EE:02")))
        assertNull(networkMac(device(mac = null)))
    }

    @Test fun link_labels() {
        assertEquals(R.string.network_link_wired, linkLabelRes("wired"))
        assertEquals(R.string.network_link_other, linkLabelRes("other"))
        assertEquals(R.string.network_link_unknown, linkLabelRes(null))
        // Un type personnalisé inconnu s'affiche « Autre » ; une détection vide s'affiche « Inconnu ».
        assertEquals(R.string.network_link_other, effectiveLinkLabelRes(device(customLink = "cpl")))
        assertEquals(R.string.network_link_unknown, effectiveLinkLabelRes(device(link = "")))
    }

    @Test fun the_sixteen_validated_rooms_are_known() {
        assertEquals(16, NETWORK_ROOMS.size)
        assertEquals(
            setOf("entree", "salon", "salle_a_manger", "cuisine", "chambre", "chambre_amis", "bureau",
                  "salle_de_bain", "wc", "buanderie", "garage", "jardin", "terrasse", "cave", "grenier", "autre"),
            NETWORK_ROOMS.map { it.key }.toSet(),
        )
        assertEquals("salon", knownRoom("salon")?.key)
        assertNull(knownRoom(null))
    }

    @Test fun old_agent_payload_still_decodes_and_new_fields_are_read() {
        val json = Json { ignoreUnknownKeys = true }
        val old = json.decodeFromString(NetworkDevice.serializer(), """{"name":"A","link":"wired","online":true}""")
        assertNull(old.ip); assertNull(old.mac); assertNull(old.customName); assertNull(old.customLink)
        val new = json.decodeFromString(NetworkDevice.serializer(),
            """{"name":"A","link":"wired","online":true,"mac":"AA:BB:CC:DD:EE:01","ip":"192.0.2.42",
                "custom_name":"Caméra","icon":"camera","room":"jardin","custom_link":"wired",
                "first_seen_at":"2026-12-01T00:00:00+00:00","last_seen_at":"2026-12-17T00:00:00+00:00"}""")
        assertEquals("192.0.2.42", new.ip)
        assertEquals("Caméra", new.customName)
        assertEquals("2026-12-01T00:00:00+00:00", new.firstSeenAt)
    }

    @Test fun chip_filter_uses_the_effective_link_like_the_counters() {
        val d = device(customLink = "wired", link = "wifi")
        assertEquals(listOf(d.name), sortNetworkDevices(listOf(d), NetworkFilter.Wired).map { it.name })
        assertEquals(emptyList<String>(), sortNetworkDevices(listOf(d), NetworkFilter.Wifi).map { it.name })
    }
}
