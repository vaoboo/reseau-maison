package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * VAO-63 : action d'une rangée d'infrastructure de l'Accueil.
 * Freebox et Agent (PC) ouvrent Statistiques, Home Assistant ouvre Entités,
 * Appareils Tapo ouvre son panneau seulement avec des données (/status présent).
 * Sans données (placeholders), Agent et Tapo gardent le comportement actuel :
 * aucune action. Les équivalences Freebox / Home Assistant sont inchangées.
 */
class HomeInfraActionModelTest {
    @Test
    fun freebox_opensStats_withOrWithoutStatus() {
        assertEquals(HomeInfraAction.Stats, homeInfraAction("freebox", hasStatus = true))
        assertEquals(HomeInfraAction.Stats, homeInfraAction("freebox", hasStatus = false))
    }

    @Test
    fun agent_opensStats_whenStatusPresent() {
        assertEquals(HomeInfraAction.Stats, homeInfraAction("agent", hasStatus = true))
    }

    @Test
    fun agent_noAction_whenNoStatus_placeholder() {
        assertEquals(HomeInfraAction.None, homeInfraAction("agent", hasStatus = false))
    }

    @Test
    fun homeAssistant_opensEntities_withOrWithoutStatus() {
        assertEquals(HomeInfraAction.Entities, homeInfraAction("home_assistant", hasStatus = true))
        assertEquals(HomeInfraAction.Entities, homeInfraAction("home_assistant", hasStatus = false))
    }

    @Test
    fun tapo_opensPanelOnlyWhenStatusPresent() {
        assertEquals(HomeInfraAction.TapoPanel, homeInfraAction("tapo", hasStatus = true))
        assertEquals(HomeInfraAction.None, homeInfraAction("tapo", hasStatus = false))
    }

    @Test
    fun otherIds_noAction() {
        assertEquals(HomeInfraAction.None, homeInfraAction("meross:plug", hasStatus = true))
        assertEquals(HomeInfraAction.None, homeInfraAction("ha:device.1", hasStatus = true))
        assertEquals(HomeInfraAction.None, homeInfraAction("", hasStatus = true))
        assertEquals(HomeInfraAction.None, homeInfraAction("unknown", hasStatus = false))
    }
}
