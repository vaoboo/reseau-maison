package fr.maison.reseau.ui

import fr.maison.reseau.R
import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-90 : catalogue d'icônes d'équipement (repli routeur, clés uniques). */
class NetworkIconsTest {
    @Test fun keys_are_unique_and_the_default_is_first() {
        assertEquals(NETWORK_ICONS.size, NETWORK_ICONS.map { it.key }.toSet().size)
        assertEquals("router", NETWORK_ICONS.first().key)
    }

    @Test fun unknown_or_null_falls_back_to_the_router() {
        assertEquals(AppIcons.Router, networkIcon(null))
        assertEquals(AppIcons.Router, networkIcon("salle_jeux"))
        assertEquals(R.string.network_icon_router, networkIconLabel("salle_jeux"))
    }

    @Test fun each_choice_returns_its_own_drawn_icon() {
        for (choice in NETWORK_ICONS) assertEquals(choice.icon, networkIcon(choice.key))
        assertEquals("Phone", AppIcons.Phone.name)
        assertEquals("Tv", AppIcons.Tv.name)
        assertEquals("Speaker", AppIcons.Speaker.name)
        assertEquals("Printer", AppIcons.Printer.name)
    }
}
