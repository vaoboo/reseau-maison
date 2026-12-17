package fr.maison.reseau.ui

import fr.maison.reseau.Entity
import fr.maison.reseau.EntityGroup
import fr.maison.reseau.EntityRow
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class SuivisModelTest {
    private fun row(id: String, down: Boolean = false, device: String? = null) = EntityRow(
        Entity(
            id, id.substringBefore('.'), if (down) "unavailable" else "on", id, null,
            "2026-12-17T10:00:00+00:00", JsonObject(emptyMap()), device, device,
        ),
        availabilityPct = 100.0,
        currentlyDown = down,
    )

    @Test
    fun counts_only_followed_rows() {
        val rows = listOf(row("light.a"), row("light.b", down = true), row("light.c"))
        assertEquals(SuivisCounts(2, 1, 1), suivisCounts(rows, setOf("light.a", "light.b")))
    }

    @Test
    fun groups_reuse_device_grouping() {
        val rows = listOf(
            row("light.a", device = "d1"), row("light.b", device = "d1"), row("light.c", device = "d2"),
        )
        val groups = suivisGroups(rows, setOf("light.a", "light.b"), devicesKnown = true)
        assertEquals(listOf("d1"), groups.map { it.key.removePrefix("device:") })
        assertEquals(2, groups.single().rows.size)
    }

    @Test
    fun empty_selection_gives_no_group() {
        assertEquals(
            emptyList<EntityGroup>(),
            suivisGroups(listOf(row("light.a")), emptySet(), devicesKnown = true),
        )
    }
}
