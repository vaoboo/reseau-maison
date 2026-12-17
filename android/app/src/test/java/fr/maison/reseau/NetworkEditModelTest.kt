package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-90 : brouillon d'édition d'un appareil (nom, icône, pièce, type de connexion). */
class NetworkEditModelTest {
    private fun device(
        name: String = "Tapo-Cam-jardin", link: String = "wifi",
        customName: String? = null, icon: String? = null, room: String? = null, customLink: String? = null,
    ) = NetworkDevice(
        key = name, name = name, link = link, online = true,
        customName = customName, icon = icon, room = room, customLink = customLink,
    )

    @Test fun draft_of_and_back_is_stable() {
        val d = device(customName = "Caméra", icon = "camera", room = "jardin", customLink = "wired")
        assertEquals(d.customName, draftOf(d).name)
        assertFalse(draftOf(d).changedFrom(d))
    }

    @Test fun blank_name_means_automatic() {
        assertNull(EditDraft(name = "   ").toBody().customName)
        assertEquals("Caméra", EditDraft(name = " Caméra ").toBody().customName)
    }

    @Test fun changing_one_field_marks_the_draft_changed() {
        assertTrue(draftOf(device()).copy(room = "salon").changedFrom(device()))
    }

    @Test fun unknown_stored_values_are_kept_until_changed() {
        assertEquals("salle_jeux", draftOf(device(room = "salle_jeux")).room)
    }

    @Test fun a_saved_profile_replaces_the_list_values_without_a_reload() {
        val d = device(customName = "Ancien", room = "salon")
        val p = NetworkProfile("AA:BB:CC:DD:EE:01", customName = "Caméra", icon = "camera", room = "jardin", customLink = "wired")
        val merged = d.withProfile(p)
        assertEquals("Caméra", merged.customName)
        assertEquals("jardin", merged.room)
        assertEquals("wired", merged.customLink)
        assertEquals("camera", merged.icon)
        assertEquals(d, d.withProfile(null))
    }
}
