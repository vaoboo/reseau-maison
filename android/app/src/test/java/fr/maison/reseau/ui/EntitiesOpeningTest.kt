package fr.maison.reseau.ui

import fr.maison.reseau.EntityFilter
import fr.maison.reseau.OPENING_FILTER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** VAO-19 : filtre d'ouverture d'Entités (« Voir tout » de À surveiller ouvre la puce « Avec coupures »). */
class EntitiesOpeningTest {
    @Test
    fun seeWatchAllOpensTheWithOutageChip() {
        assertEquals(EntityFilter.WithOutage, nextOpeningFilter(Screen.Stats, Screen.Entities, EntityFilter.WithOutage))
    }

    @Test
    fun openingFromAnotherTabUsesTheRequestedFilter() {
        assertEquals(OPENING_FILTER, nextOpeningFilter(Screen.Home, Screen.Entities, OPENING_FILTER))
    }

    @Test
    fun backFromDetailKeepsTheCurrentList() {
        assertNull(nextOpeningFilter(Screen.Detail, Screen.Entities, EntityFilter.WithOutage))
    }

    @Test
    fun stayingInEntitiesDoesNotReload() {
        assertNull(nextOpeningFilter(Screen.Entities, Screen.Entities, OPENING_FILTER))
    }
}
