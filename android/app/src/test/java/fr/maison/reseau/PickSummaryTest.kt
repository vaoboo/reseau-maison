package fr.maison.reseau

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-20: résumé du panneau droit d'Entités sans sélection (tablette, Expanded). */
class PickSummaryTest {
    private fun e(id: String, name: String? = null, unit: String? = null, state: String = "on") =
        Entity(id, id.substringBefore('.'), state, name, unit, "2026-12-10T08:00:00+00:00", JsonObject(emptyMap()))

    private fun st(id: String, pct: Double?, down: Boolean = false) =
        EntityStats(entityId = id, availabilityPct = pct, currentlyDown = down)

    // Même jeu que EntityModelTest.rows() : salon/chambre/température disponibles, prise unavailable, TV en coupure.
    private fun rows() = mergeAvailability(
        listOf(
            e("light.salon", "Salon"), e("light.chambre", "Chambre"), e("sensor.temp", "Température"),
            e("switch.prise", "Prise bureau", state = "unavailable"), e("switch.tv", "TV"),
        ),
        listOf(st("light.salon", 100.0), st("switch.tv", 90.0, down = true)),
    )

    @Test
    fun pick_entity_summary_counts_filtered_rows_and_unavailable_among_them() {
        val r = rows()
        assertEquals(PickSummary(filtered = 5, unavailable = 2), pickEntitySummary(r, EntityFilter.All, ""))
        // suit la puce de type
        assertEquals(PickSummary(filtered = 2, unavailable = 0), pickEntitySummary(r, EntityFilter(type = "light"), ""))
        // suit la recherche (nom/identifiant) et ne compte que les indisponibles du résultat
        assertEquals(PickSummary(filtered = 1, unavailable = 1), pickEntitySummary(r, EntityFilter.All, "prise"))
        assertEquals(PickSummary(filtered = 1, unavailable = 0), pickEntitySummary(r, EntityFilter.All, "chambre"))
        // suit le filtre de disponibilité
        assertEquals(PickSummary(filtered = 2, unavailable = 2), pickEntitySummary(r, EntityFilter.Unavailable, ""))
        assertEquals(PickSummary(filtered = 0, unavailable = 0), pickEntitySummary(r, EntityFilter.All, "zzz"))
        // liste vide
        assertEquals(PickSummary(filtered = 0, unavailable = 0), pickEntitySummary(emptyList(), EntityFilter.All, ""))
    }
}
