package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-22 : une seule phrase pour TalkBack, l'état n'apparaît que quand il y en a un. */
class KpiCardA11yTest {
    @Test
    fun withState_announcesTitleValueAndState() {
        assertEquals(
            "Trafic moyen, non disponible, statistiques indisponibles",
            kpiCardDescription("Trafic moyen", "non disponible", "statistiques indisponibles"),
        )
    }

    @Test
    fun withoutState_announcesTitleAndValueOnly() {
        assertEquals(
            "Disponibilité de la box, 99,8 %",
            kpiCardDescription("Disponibilité de la box", "99,8 %", null),
        )
    }
}
