package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStats
import org.junit.Assert.assertEquals
import org.junit.Test

class StatsFollowedTest {
    private fun comp(id: String) = ComponentStats(id, id, availabilityPct = 99.0)

    @Test
    fun devices_group_keeps_only_followed_ones() {
        val devices = listOf(comp("ha:d1"), comp("ha:d2"), comp("meross:switch.a"))
        assertEquals(
            listOf("ha:d1", "meross:switch.a"),
            filterStatsDevices(devices, setOf("ha:d1", "meross:switch.a")).map { it.id },
        )
    }

    @Test
    fun empty_followed_hides_every_device() {
        assertEquals(emptyList<ComponentStats>(), filterStatsDevices(listOf(comp("ha:d1")), emptySet()))
    }

    @Test
    fun component_ids_cover_ha_devices_and_meross_primary() {
        val rows = listOf(
            fr.maison.reseau.EntityRow(
                fr.maison.reseau.Entity(
                    "light.a", "light", "on", "A", null, "2026-12-17T10:00:00+00:00",
                    kotlinx.serialization.json.JsonObject(emptyMap()), "d1", "Appareil 1",
                ),
                availabilityPct = null, currentlyDown = false,
            ),
        )
        assertEquals(setOf("ha:d1", "meross:light.a"), followedComponentIds(rows, setOf("light.a")))
    }
}
