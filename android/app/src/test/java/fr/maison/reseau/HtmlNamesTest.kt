package fr.maison.reseau

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlNamesTest {
    private fun e(id: String, name: String?, deviceId: String? = null, deviceName: String? = null) =
        Entity(id, id.substringBefore('.'), "on", name, null, "2026-12-10T08:00:00+00:00", JsonObject(emptyMap()), deviceId, deviceName)

    private fun rows(vararg list: Entity) = mergeAvailability(list.toList(), emptyList())

    @Test
    fun search_finds_an_escaped_name_by_its_decoded_text() {
        val entity = e("media_player.tv", "50&quot; QLED")
        assertEquals(listOf("media_player.tv"), filterEntities(listOf(entity), "50\"").map { it.entityId })
        assertEquals(listOf("media_player.tv"), filterRows(rows(entity), EntityFilter.All, "50\"").map { it.entity.entityId })
        assertEquals(listOf("media_player.tv"), filterRows(rows(entity), EntityFilter.All, "qled").map { it.entity.entityId })
    }

    @Test
    fun group_headers_and_short_names_use_the_decoded_device_name() {
        val g = groupRows(
            rows(
                e("switch.p1", "50&quot; QLED HDMI", "d1", "50&quot; QLED"),
                e("switch.p2", "50&quot; QLED USB", "d1", "50&quot; QLED"),
            ),
            devicesKnown = true,
        )
        assertEquals("50\" QLED", g.single().label)
        assertEquals(listOf("HDMI", "USB"), g.single().rows.map { it.title })
    }

    @Test
    fun groups_by_domain_show_decoded_names() {
        val g = groupRows(rows(e("media_player.tv", "Sonos &amp; Cie")), devicesKnown = false)
        assertEquals("Sonos & Cie", g.single().rows.single().title)
    }
}
