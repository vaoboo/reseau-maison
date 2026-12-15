package fr.maison.reseau

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Decodes GET /network exactly as the running agent answers it. */
class NetworkDecodeTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun decodesAgentPayloadWithFloatAvailabilityAndNoKey() {
        val payload = """
            {"available":true,"error":null,"polled_at":"2026-12-15T03:13:46+00:00",
             "counts":{"total":2,"wired":2,"wifi":0,"new":0,"unknown":0,"silent":0},
             "devices":[
               {"name":"A","vendor":null,"link":"wired","online":true,"unknown":false,"new":false,
                "availability_60":100.0,"first_seen_at":"2026-12-01T00:00:00+00:00",
                "last_seen_at":"2026-12-15T00:00:00+00:00","component":"net:aa"}
             ]}
        """.trimIndent()
        val r = json.decodeFromString(NetworkResponse.serializer(), payload)
        assertTrue(r.available)
        assertEquals(2, r.counts.total)
        val d = r.devices.single()
        assertEquals("A", d.name)
        assertEquals(100, d.availability60)
        assertEquals("", d.key)
    }

    @Test
    fun decodesWholePercentFromAgentWithoutRounding() {
        val payload = """
            {"available":true,"counts":{"total":1,"wired":0,"wifi":1,"new":1,"unknown":0,"silent":0},
             "devices":[{"name":"B","link":"wifi","online":false,"unknown":true,"new":true,
                "availability_60":99.5}]}
        """.trimIndent()
        val r = json.decodeFromString(NetworkResponse.serializer(), payload)
        assertEquals(100, r.devices.single().availability60)
        assertTrue(r.devices.single().isNew)
    }
}
