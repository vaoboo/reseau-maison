package fr.maison.reseau

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityModelTest {
    private fun e(id: String, name: String? = null, unit: String? = null, state: String = "on") =
        Entity(id, id.substringBefore('.'), state, name, unit, "2026-12-10T08:00:00+00:00", JsonObject(emptyMap()))

    @Test
    fun group_by_domain_sorts_domains_and_names() {
        val g = groupByDomain(
            listOf(
                e("sensor.b", "beta"),
                e("light.z", "Zed"),
                e("sensor.a", "Alpha"),
                e("sensor.c", "alpha"),
                e("light.y", "yak"),
            ),
        )
        assertEquals(listOf("light", "sensor"), g.keys.toList())
        assertEquals(listOf("light.y", "light.z"), g.getValue("light").map { it.entityId })
        // case-insensitive name order, tie broken by entityId
        assertEquals(listOf("sensor.a", "sensor.c", "sensor.b"), g.getValue("sensor").map { it.entityId })
    }

    @Test
    fun filter_matches_entity_id_and_friendly_name_ignoring_case() {
        val all = listOf(e("sensor.temp_salon", "Température Salon"), e("light.kitchen", "Cuisine"))
        assertEquals(listOf("sensor.temp_salon"), filterEntities(all, "TEMP_SAL").map { it.entityId })
        assertEquals(listOf("light.kitchen"), filterEntities(all, "  cuis ").map { it.entityId })
        assertTrue(filterEntities(all, "zzz").isEmpty())
    }

    @Test
    fun filter_blank_query_returns_all() {
        val all = listOf(e("a.b"), e("c.d"))
        assertEquals(all, filterEntities(all, ""))
        assertEquals(all, filterEntities(all, "   "))
    }

    @Test
    fun entity_without_name_or_unit_falls_back_to_id_and_bare_state() {
        val x = e("sensor.x", state = "12")
        assertEquals("sensor.x", displayName(x))
        assertEquals("12", displayState(x))
        assertEquals("12", displayState(e("sensor.x", unit = "  ", state = "12")))
        assertEquals("21.5 °C", displayState(e("sensor.t", "T", "°C", "21.5")))
    }

    @Test
    fun group_by_domain_on_empty_list_is_empty() {
        assertTrue(groupByDomain(emptyList()).isEmpty())
    }

    @Test
    fun attributes_are_sorted_by_key_and_values_rendered() {
        val attrs = JsonObject(
            mapOf(
                "z" to JsonPrimitive("txt"),
                "a" to JsonNull,
                "m" to JsonArray(listOf(JsonPrimitive(1), JsonPrimitive("x"))),
                "n" to JsonPrimitive(3),
                "o" to JsonObject(mapOf("k" to JsonPrimitive(true))),
            ),
        )
        assertEquals(
            listOf(
                "a" to "null",
                "m" to """[1,"x"]""",
                "n" to "3",
                "o" to """{"k":true}""",
                "z" to "txt",
            ),
            attributePairs(attrs),
        )
    }
}
