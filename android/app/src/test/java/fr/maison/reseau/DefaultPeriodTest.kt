package fr.maison.reseau

import fr.maison.reseau.ui.Thresholds
import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-87 : la période par défaut, partagée par Statistiques, Entités et Détail, est de 7 jours. */
class DefaultPeriodTest {
    @Test
    fun defaultPeriodIsSevenDaysEverywhere() {
        assertEquals(7, DEFAULT_PERIOD)
        assertEquals(7, Thresholds.DEFAULT_PERIOD)
    }
}
