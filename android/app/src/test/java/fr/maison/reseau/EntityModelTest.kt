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

    private fun st(id: String, pct: Double?, down: Boolean = false) =
        EntityStats(entityId = id, availabilityPct = pct, currentlyDown = down)

    private fun rows() = mergeAvailability(
        listOf(
            e("light.salon", "Salon"), e("light.chambre", "Chambre"), e("sensor.temp", "Température"),
            e("switch.prise", "Prise bureau", state = "unavailable"), e("switch.tv", "TV"),
        ),
        listOf(st("light.salon", 100.0), st("switch.tv", 90.0, down = true)),
    )

    @Test
    fun merge_availability_matches_by_entity_id_and_leaves_null_otherwise() {
        val r = rows()
        assertEquals(100.0, r.first { it.entity.entityId == "light.salon" }.availabilityPct!!, 0.0)
        assertEquals(null, r.first { it.entity.entityId == "sensor.temp" }.availabilityPct)
        assertTrue(r.first { it.entity.entityId == "switch.tv" }.currentlyDown)
    }

    @Test
    fun unavailable_filter_keeps_unavailable_or_currently_down_and_matches_chip_count() {
        val r = rows()
        val ids = filterRows(r, EntityFilter.Unavailable, "").map { it.entity.entityId }
        assertEquals(listOf("switch.prise", "switch.tv"), ids)
        assertEquals(ids.size, unavailableCount(r))
        val unknown = mergeAvailability(listOf(e("sensor.u", state = "unknown")), emptyList())
        assertEquals(0, filterRows(unknown, EntityFilter.Unavailable, "").size)
        assertEquals(0, unavailableCount(unknown))
    }

    @Test
    fun unknown_with_open_outage_stays_unavailable() {
        assertTrue(isUnavailable(EntityRow(e("button.x", state = "unknown"), 100.0, currentlyDown = true)))
    }

    @Test
    fun unavailable_without_stats_stays_unavailable() {
        val r = mergeAvailability(listOf(e("switch.y", state = "unavailable")), emptyList()).single()
        assertTrue(isUnavailable(r))
        assertEquals(null, r.availabilityPct)
    }

    @Test
    fun unknown_state_reads_inconnu() {
        assertEquals("Inconnu", entityStateText(e("button.x", state = "unknown")))
        val row = EntityRow(e("button.x", state = "unknown"), 100.0, currentlyDown = false)
        assertEquals("Inconnu", rowStateText(row, java.time.Instant.parse("2026-12-10T09:00:00Z")) { "1 h" })
    }

    @Test
    fun domain_filter_combines_with_search_on_name_and_id() {
        val r = rows()
        assertEquals(
            listOf("light.chambre"),
            filterRows(r, EntityFilter.Domain("light"), "CHAM").map { it.entity.entityId },
        )
        assertEquals(
            listOf("switch.prise"),
            filterRows(r, EntityFilter.Domain("switch"), "switch.pri").map { it.entity.entityId },
        )
        assertEquals(1, filterRows(r, EntityFilter.Domain("sensor"), "").size)
    }

    @Test
    fun groups_use_french_labels_with_counts_and_sorted_names() {
        val g = groupRowsByDomain(rows())
        assertEquals(
            listOf("Lumières · 2", "Capteurs · 1", "Prises · 2"),
            g.entries.sortedBy { listOf("light", "sensor", "switch").indexOf(it.key) }
                .map { "${domainLabel(it.key)} · ${it.value.size}" },
        )
        assertEquals(listOf("light.chambre", "light.salon"), g.getValue("light").map { it.entity.entityId })
        assertEquals("custom_domain", domainLabel("custom_domain"))
    }

    @Test
    fun new_domains_have_french_labels() {
        assertEquals("Tâches IA", domainLabel("ai_task"))
        assertEquals("Alarmes", domainLabel("alarm_control_panel"))
        assertEquals("Alarme (alarm_control_panel)", typeLabel("alarm_control_panel"))
        assertEquals("Caméra (camera)", typeLabel("camera"))
    }

    @Test
    fun unknown_domain_type_label_is_not_repeated() {
        assertEquals("custom_domain", typeLabel("custom_domain"))
        assertEquals("custom_domain", domainLabel("custom_domain"))
    }

    @Test
    fun groups_are_sorted_by_displayed_label() {
        val r = mergeAvailability(
            listOf("switch", "alarm_control_panel", "ai_task", "light", "custom_domain", "automation")
                .map { e("$it.x") },
            emptyList(),
        )
        assertEquals(
            listOf("alarm_control_panel", "automation", "custom_domain", "light", "switch", "ai_task"),
            groupRowsByDomain(r).keys.toList(),
        )
    }

    @Test
    fun search_ignores_accents_and_case() {
        val all = listOf(e("sensor.temp", "Température Salon"), e("light.k", "Cuisine"))
        assertEquals(listOf("sensor.temp"), filterEntities(all, "TEMPERATURE").map { it.entityId })
        assertEquals(listOf("light.k"), filterEntities(all, "cuísine").map { it.entityId })
    }

    private fun light(state: String, brightness: Int? = null) = Entity(
        "light.x", "light", state, "X", null, "2026-12-10T08:00:00+00:00",
        JsonObject(if (brightness == null) emptyMap() else mapOf("brightness" to JsonPrimitive(brightness))),
    )

    @Test
    fun state_text_is_french_for_on_off_and_formats_numbers() {
        assertEquals("Allumée · 80 %", entityStateText(light("on", 204)))
        assertEquals("Allumée", entityStateText(light("on")))
        assertEquals("Éteinte", entityStateText(light("off")))
        assertEquals("21,5 °C", entityStateText(e("sensor.t", "T", "°C", "21.5")))
        assertEquals("58 %", entityStateText(e("sensor.h", "H", "%", "58")))
        assertEquals("closed", entityStateText(e("binary_sensor.d", "D", state = "closed")))
    }

    private fun binary(deviceClass: String?, state: String) = Entity(
        "binary_sensor.x", "binary_sensor", state, "X", null, "2026-12-10T08:00:00+00:00",
        JsonObject(if (deviceClass == null) emptyMap() else mapOf("device_class" to JsonPrimitive(deviceClass))),
    )

    @Test
    fun door_sensors_read_ouverte_fermee_and_only_lights_and_switches_get_the_grey_badge() {
        assertEquals("Fermée", entityStateText(binary("door", "off")))
        assertEquals("Ouverte", entityStateText(binary("window", "on")))
        assertEquals("Rien", entityStateText(binary("motion", "off")))
        assertEquals("unavailable", entityStateText(binary("door", "unavailable")))
        assertTrue(isGreyOff(light("off")))
        assertTrue(!isGreyOff(binary("door", "off")))
        assertTrue(!isGreyOff(binary(null, "off")))
    }

    private val paris = java.time.ZoneId.of("Europe/Paris")
    private val dec11 = java.time.LocalDate.of(2026, 12, 11)

    @Test
    fun timestamp_states_of_buttons_and_events_are_readable() {
        val pressed = "2026-12-10T18:09:00.123456+00:00"
        assertEquals("Appuyé hier 19:09", entityStateText(e("button.b", state = pressed), paris, dec11))
        assertEquals("Appuyé hier 19:09", entityStateText(e("input_button.b", state = pressed), paris, dec11))
        assertEquals("Dernier : 10/12 19:09", entityStateText(e("event.e", state = pressed), paris, java.time.LocalDate.of(2026, 12, 12)))
        assertEquals("Inconnu", entityStateText(e("button.b", state = "unknown"), paris, dec11))
        assertEquals("2026-13-45", entityStateText(e("button.b", state = "2026-13-45"), paris, dec11))
    }

    @Test
    fun non_opening_detectors_read_detecte_or_rien() {
        assertEquals("Détecté", entityStateText(binary("motion", "on")))
        assertEquals("Rien", entityStateText(binary(null, "off")))
    }

    @Test
    fun common_home_assistant_states_are_translated() {
        val table = mapOf(
            "home" to "À la maison", "not_home" to "Absent", "idle" to "Inactif", "playing" to "Lecture",
            "paused" to "En pause", "above_horizon" to "Levé", "below_horizon" to "Couché",
            "locked" to "Verrouillée", "unlocked" to "Déverrouillée",
        )
        table.forEach { (raw, fr) -> assertEquals(fr, entityStateText(e("x.y", state = raw))) }
        assertEquals("heat_cool", entityStateText(e("climate.c", state = "heat_cool")))
    }

    @Test
    fun domain_chips_list_frequent_domains_with_french_labels_and_group_the_rest_in_autres() {
        val chips = domainChips(rows())
        assertEquals(listOf("Lumières", "Prises", "Capteurs"), chips.map { it.label })
        val many = mergeAvailability(
            listOf("a", "b", "c", "d", "light", "light", "x").mapIndexed { i, d -> e("$d.$i") },
            emptyList(),
        )
        val c = domainChips(many)
        assertEquals("Autres", c.last().label)
        assertEquals(
            many.size - c.dropLast(1).sumOf { it.count },
            filterRows(many, EntityFilter.Domain(c.last().domain), "").size,
        )
    }

    @Test
    fun attributes_are_split_into_known_then_others() {
        // V3.2-22 (G14): known keys translated, sorted by label; raw keys kept, after, under "Autres attributs".
        val attrs = JsonObject(
            mapOf(
                "supported_features" to JsonPrimitive(0),
                "unit_of_measurement" to JsonPrimitive("°C"),
                "restored" to JsonPrimitive(true),
                "device_class" to JsonPrimitive("temperature"),
                "friendly_name" to JsonPrimitive("Salon"),
            ),
        )
        val g = groupAttributes(attrs)
        assertEquals(listOf("Classe d'appareil" to "temperature", "Unité" to "°C"), g.known)
        assertEquals(listOf("restored" to "true", "supported_features" to "0"), g.others)
    }

    @Test
    fun homonyms_get_the_end_of_their_entity_id() {
        // V3.2-22 (G15): only entities sharing a display name (case and accents ignored) get a hint.
        val list = listOf(
            e("button.camera_salon_tilt_down", "Tilt down"),
            e("button.camera_bureau_tilt_down", "tilt down"),
            e("light.salon", "Salon"),
            e("light.cuisine", "Cuisine"),
            e("switch.cuisine", "Cuisine"),
        )
        assertEquals(
            mapOf(
                "button.camera_salon_tilt_down" to "camera_salon_tilt_down",
                "button.camera_bureau_tilt_down" to "camera_bureau_tilt_down",
                // Same object id in two domains: the whole entity_id.
                "light.cuisine" to "light.cuisine",
                "switch.cuisine" to "switch.cuisine",
            ),
            homonymHints(list),
        )
        assertEquals(emptyMap<String, String>(), homonymHints(listOf(e("light.a", "A"), e("light.b", "B"))))
    }
}
