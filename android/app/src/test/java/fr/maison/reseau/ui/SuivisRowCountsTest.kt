package fr.maison.reseau.ui

import fr.maison.reseau.Entity
import fr.maison.reseau.EntityRow
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-78 : la ligne « Suivis » de l'Accueil ne compte que la sélection de suivi de cet appareil. */
class SuivisRowCountsTest {
    private fun row(id: String, down: Boolean = false) = EntityRow(
        Entity(id, id.substringBefore('.'), if (down) "unavailable" else "on", id, null, "2026-12-17T10:00:00+00:00",
            JsonObject(emptyMap())),
        availabilityPct = 100.0,
        currentlyDown = down,
    )

    @Test
    fun empty_selection_is_zero_even_with_entities_present() {
        // Les compteurs venaient des composants /status : une sélection vide doit afficher 0, pas 1.
        assertEquals(SuivisCounts(0, 0, 0), suivisRowCounts(emptySet(), listOf(row("light.a"), row("light.b"))))
    }

    @Test
    fun not_loaded_yet_is_zero() {
        assertEquals(SuivisCounts(0, 0, 0), suivisRowCounts(null, listOf(row("light.a"))))
    }

    @Test
    fun counts_followed_rows_online_and_offline() {
        val rows = listOf(row("light.a"), row("light.b", down = true), row("light.c"))
        assertEquals(SuivisCounts(2, 1, 1), suivisRowCounts(setOf("light.a", "light.b"), rows))
    }
}
