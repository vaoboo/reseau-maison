package fr.maison.reseau

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

/** VAO-19 : puce « Avec coupures », compteur et lien « Voir tout » de À surveiller. */
class EntityWithOutageTest {
    private fun row(id: String, outages: Int, domain: String = "cover") = EntityRow(
        Entity(id, domain, "on", id, null, "2026-12-10T08:00:00+00:00", JsonObject(emptyMap())),
        availabilityPct = 99.0,
        currentlyDown = false,
        outageCount = outages,
    )

    @Test
    fun mergeCarriesTheOutageCount() {
        val merged = mergeAvailability(
            listOf(Entity("cover.a", "cover", "on", "Volet", null, "2026-12-10T08:00:00+00:00", JsonObject(emptyMap()))),
            listOf(EntityStats("cover.a", outageCount = 3)),
        )
        assertEquals(3, merged.single().outageCount)
    }

    @Test
    fun withOutageKeepsOnlyEntitiesWithAtLeastOneOutage() {
        val rows = listOf(row("cover.a", 1), row("cover.b", 0))
        val kept = filterRows(rows, EntityFilter(Availability.WithOutage), "")
        assertEquals(listOf("cover.a"), kept.map { it.entity.entityId })
    }

    @Test
    fun countsFollowTheTypeChip() {
        val rows = listOf(row("cover.a", 2), row("cover.b", 0), row("light.c", 1, "light"))
        assertEquals(1, availabilityCounts(rows, "cover").withOutage)
        assertEquals(2, availabilityCounts(rows, null).withOutage)
    }

    @Test
    fun filterRowsCombinesWithOutageAndType() {
        val rows = listOf(row("cover.a", 2), row("cover.b", 0), row("light.c", 1, "light"))
        val kept = filterRows(rows, EntityFilter(Availability.WithOutage, "cover"), "")
        assertEquals(listOf("cover.a"), kept.map { it.entity.entityId })
    }
}
