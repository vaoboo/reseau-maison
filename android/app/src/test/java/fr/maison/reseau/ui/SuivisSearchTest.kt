package fr.maison.reseau.ui

import fr.maison.reseau.Entity
import fr.maison.reseau.EntityRow
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-79 : recherche sur l'écran Suivis (même règle que la recherche d'Entités). */
class SuivisSearchTest {
    private fun row(id: String, name: String, device: String? = null) = EntityRow(
        Entity(id, id.substringBefore('.'), "on", name, null, "2026-12-17T10:00:00+00:00", JsonObject(emptyMap()), device, device),
        availabilityPct = 100.0,
        currentlyDown = false,
    )

    private val rows = listOf(
        row("light.salon", "Lampe Salon", device = "d1"),
        row("switch.bureau", "Prise Bureau", device = "d1"),
        row("cover.portail", "Portail", device = "d2"),
    )
    private val ids = rows.mapTo(HashSet()) { it.entity.entityId }

    @Test
    fun blank_query_keeps_every_group() {
        val groups = suivisSearchGroups(rows, ids, devicesKnown = true, query = "")
        assertEquals(2, groups.size)
        assertEquals(3, groups.sumOf { it.rows.size })
    }

    @Test
    fun query_filters_on_display_name_and_drops_empty_groups() {
        val groups = suivisSearchGroups(rows, ids, devicesKnown = true, query = "bureau")
        assertEquals(1, groups.size)
        assertEquals(listOf("switch.bureau"), groups.single().rows.map { it.row.entity.entityId })
    }

    @Test
    fun query_ignores_case_and_accents() {
        val groups = suivisSearchGroups(rows, ids, devicesKnown = true, query = "SALON")
        assertEquals(listOf("light.salon"), groups.flatMap { g -> g.rows.map { it.row.entity.entityId } })
    }

    @Test
    fun no_match_gives_no_group() {
        assertTrue(suivisSearchGroups(rows, ids, devicesKnown = true, query = "introuvable").isEmpty())
    }

    @Test
    fun unfollowed_rows_are_never_shown() {
        val groups = suivisSearchGroups(rows, setOf("light.salon"), devicesKnown = true, query = "")
        assertEquals(listOf("light.salon"), groups.flatMap { g -> g.rows.map { it.row.entity.entityId } })
    }
}
