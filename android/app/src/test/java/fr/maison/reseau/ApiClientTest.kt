package fr.maison.reseau

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ApiClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun api(
        baseUrl: String = server.url("/").toString(),
        client: OkHttpClient = OkHttpClient(),
    ) = AgentApi(baseUrl, "secret", client)

    @Test
    fun status_tapo_offline_list_is_read_and_optional() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"generated_at":"2026-12-10T10:00:00+00:00","components":[
                  {"id":"tapo","label":"Wifi Tapo","ok":false,"detail":"1/2","metrics":{"online":1,"total":2},
                   "offline":["switch.b"],"checked_at":"2026-12-10T09:59:50+00:00"},
                  {"id":"freebox","label":"Freebox","ok":true,"detail":null,"metrics":{},
                   "checked_at":"2026-12-10T09:59:50+00:00"}]}""",
            ),
        )
        val comps = (api().status() as ApiResult.Ok).value.components
        assertEquals(listOf("switch.b"), comps[0].offline)
        assertEquals(emptyList<String>(), comps[1].offline)  // older agent: no key
    }

    @Test
    fun status_200_is_parsed() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"generated_at":"2026-12-10T10:00:00+00:00","components":[
                  {"id":"freebox","label":"Freebox","ok":true,"detail":null,
                   "metrics":{"latency_ms":12,"rate":3.5},"checked_at":"2026-12-10T09:59:50+00:00","extra":1}]}""",
            ),
        )
        // trailing slash tolerated (default), and without it too
        val result = api(baseUrl = server.url("/").toString().trimEnd('/') + "/").status()

        val ok = result as ApiResult.Ok
        assertEquals("2026-12-10T10:00:00+00:00", ok.value.generatedAt)
        val c = ok.value.components.single()
        assertEquals("freebox", c.id)
        assertTrue(c.ok)
        assertNull(c.detail)
        assertEquals(12.0, c.metrics["latency_ms"]!!, 0.0) // integer JSON number
        assertEquals(3.5, c.metrics["rate"]!!, 0.0)
        assertEquals("2026-12-10T09:59:50+00:00", c.checkedAt)

        val req = server.takeRequest()
        assertEquals("/status", req.path)
        assertEquals("Bearer secret", req.getHeader("Authorization"))
    }

    @Test
    fun base_url_without_trailing_slash_works() = runTest {
        server.enqueue(MockResponse().setBody("""{"generated_at":"x","components":[]}"""))
        val result = api(baseUrl = server.url("/").toString().trimEnd('/')).status()
        assertTrue(result is ApiResult.Ok)
        assertEquals("/status", server.takeRequest().path)
    }

    @Test
    fun status_401_returns_Unauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"unauthorized"}"""))
        assertEquals(ApiResult.Unauthorized, api().status())
    }

    @Test
    fun connection_refused_returns_Unreachable() = runTest {
        val url = server.url("/").toString()
        server.shutdown()
        assertEquals(ApiResult.Unreachable, api(baseUrl = url).status())
    }

    @Test
    fun timeout_returns_Unreachable() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val client = OkHttpClient.Builder()
            .readTimeout(200, TimeUnit.MILLISECONDS)
            .callTimeout(500, TimeUnit.MILLISECONDS)
            .build()
        assertEquals(ApiResult.Unreachable, api(client = client).status())
    }

    @Test
    fun default_client_uses_5_second_timeouts() {
        val client = AgentApi.defaultClient()
        assertEquals(5000, client.connectTimeoutMillis)
        assertEquals(5000, client.readTimeoutMillis)
        assertEquals(5000, client.callTimeoutMillis)
    }

    @Test
    fun other_http_error_and_bad_body_return_Unreachable() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        assertEquals(ApiResult.Unreachable, api().status())
        server.enqueue(MockResponse().setResponseCode(200).setBody("not json"))
        assertEquals(ApiResult.Unreachable, api().status())
    }

    @Test
    fun entities_with_null_unit_and_name_are_parsed() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"generated_at":"t","entities":[
                  {"entity_id":"sensor.temp","domain":"sensor","state":"21.5","friendly_name":"Temp",
                   "unit":"°C","last_changed":"2026-12-10T09:00:00+00:00",
                   "attributes":{"a":{"b":[1,null,"x"]},"n":null}},
                  {"entity_id":"light.x","domain":"light","state":"on","friendly_name":null,
                   "unit":null,"last_changed":"","attributes":{}}]}""",
            ),
        )
        val list = (api().entities() as ApiResult.Ok).value.entities
        assertEquals(2, list.size)
        assertEquals("Temp", list[0].friendlyName)
        assertEquals("°C", list[0].unit)
        val nested = list[0].attributes["a"]!!.jsonObject["b"]!!.jsonArray
        assertEquals(3, nested.size)
        assertEquals(JsonPrimitive(1), nested[0])
        assertNull(list[1].friendlyName)
        assertNull(list[1].unit)
        assertEquals(JsonObject(emptyMap()), list[1].attributes)
        assertEquals("/entities", server.takeRequest().path)
    }

    @Test
    fun entities_old_agent_without_device_fields_reads_null_and_devices_unknown() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"generated_at":"t","entities":[{"entity_id":"light.x","domain":"light","state":"on",
                   "friendly_name":"X","unit":null,"last_changed":"","attributes":{}}]}""",
            ),
        )
        val r = (api().entities() as ApiResult.Ok).value
        assertEquals(false, r.devicesKnown)
        assertNull(r.entities.single().deviceId)
        assertNull(r.entities.single().deviceName)
    }

    @Test
    fun entities_device_fields_and_devices_known_are_read() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"generated_at":"t","devices_known":true,"entities":[
                  {"entity_id":"binary_sensor.cam_motion","domain":"binary_sensor","state":"off",
                   "friendly_name":"Caméra garage Mouvement","unit":null,"last_changed":"","attributes":{},
                   "device_id":"8f2c","device_name":"Caméra garage"},
                  {"entity_id":"sun.sun","domain":"sun","state":"above_horizon","friendly_name":"Soleil",
                   "unit":null,"last_changed":"","attributes":{},"device_id":null,"device_name":null}]}""",
            ),
        )
        val r = (api().entities() as ApiResult.Ok).value
        assertEquals(true, r.devicesKnown)
        assertEquals("8f2c", r.entities[0].deviceId)
        assertEquals("Caméra garage", r.entities[0].deviceName)
        assertNull(r.entities[1].deviceId)
        assertNull(r.entities[1].deviceName)
    }

    @Test
    fun entities_devices_known_false_is_read() = runTest {
        server.enqueue(MockResponse().setBody("""{"generated_at":"t","devices_known":false,"entities":[]}"""))
        assertEquals(false, (api().entities() as ApiResult.Ok).value.devicesKnown)
    }

    @Test
    fun entities_empty_list_is_Ok() = runTest {
        server.enqueue(MockResponse().setBody("""{"generated_at":"t","entities":[]}"""))
        assertEquals(emptyList<Entity>(), (api().entities() as ApiResult.Ok).value.entities)
    }

    @Test
    fun entities_503_returns_HaUnavailable() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(503).setBody("""{"error":"home_assistant_unreachable"}"""),
        )
        assertEquals(ApiResult.HaUnavailable, api().entities())
    }

    @Test
    fun status_503_stays_Unreachable() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        assertEquals(ApiResult.Unreachable, api().status())
    }

    private class Recorded(var readMs: Int = -1, var callMs: Long = -1)

    private fun recordingClient(rec: Recorded) = AgentApi.defaultClient().newBuilder()
        .addInterceptor { chain ->
            rec.readMs = chain.readTimeoutMillis()
            rec.callMs = TimeUnit.NANOSECONDS.toMillis(chain.call().timeout().timeoutNanos())
            chain.proceed(chain.request())
        }
        .build()

    @Test
    fun entities_uses_15_second_timeouts_and_status_keeps_5() = runTest {
        val rec = Recorded()
        server.enqueue(MockResponse().setBody("""{"generated_at":"t","entities":[]}"""))
        api(client = recordingClient(rec)).entities()
        assertEquals(15_000, rec.readMs)
        assertEquals(15_000L, rec.callMs)

        server.enqueue(MockResponse().setBody("""{"generated_at":"x","components":[]}"""))
        api(client = recordingClient(rec)).status()
        assertEquals(5_000, rec.readMs)
        assertEquals(5_000L, rec.callMs)
    }

    private val componentsJson = """{"generated_at":"2026-12-10T10:00:00Z","days":30,"observed_pct":99.5,"components":[
      {"id":"freebox","label":"Freebox","availability_pct":99.812,"outage_count":1,"total_downtime_s":300,"longest_outage_s":300,
       "daily":[{"date":"2026-12-09","availability_pct":100.0},{"date":"2026-12-10","availability_pct":99.5}]},
      {"id":"home_assistant","label":"Home Assistant","availability_pct":98.0,"outage_count":2,"total_downtime_s":7200,"longest_outage_s":6600,"daily":[]},
      {"id":"tapo","label":"Tapo","availability_pct":null,"daily":[]},
      {"id":"x","label":"X","availability_pct":100.0,"daily":[]}]}"""

    @Test
    fun statsComponents_builds_request_and_parses() = runTest {
        server.enqueue(MockResponse().setBody(componentsJson))
        val ok = api().statsComponents(days = 30) as ApiResult.Ok
        val req = server.takeRequest()
        assertEquals("/stats/components?days=30", req.path)
        assertEquals("Bearer secret", req.getHeader("Authorization"))
        assertEquals(4, ok.value.components.size)
        assertEquals(2, ok.value.components[0].daily.size)
        assertNull(ok.value.components[2].availabilityPct)
    }

    @Test
    fun statsBox_reads_availability_object_and_missing_range_is_null() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"generated_at":"2026-12-10T10:00:00Z","days":7,
                "availability":{"id":"freebox","label":"Freebox","availability_pct":99.9,"outage_count":0,"daily":[]},
                "speeds":{"summary":{"rate_down_mbps":{"avg":41.3,"min":10.0,"max":90.5},"rate_up_mbps":null,
                  "line_down_mbps":{"avg":500.0,"min":400.0,"max":600.0}},
                 "daily":[{"date":"2026-12-10","rate_up_mbps":{"avg":5.0,"min":1.0,"max":9.0}}]}}""",
            ),
        )
        val box = (api().statsBox(7) as ApiResult.Ok).value
        assertEquals("/stats/box?days=7", server.takeRequest().path)
        assertEquals(99.9, box.availability!!.availabilityPct!!, 0.0)
        assertEquals(41.3, box.speeds.summary!!.rateDown!!.avg!!, 0.0)
        assertNull(box.speeds.summary!!.rateUp)
        assertNull(box.speeds.summary!!.lineUp)
        val day = box.speeds.daily.single()
        assertNull(day.rateDown)
        assertEquals(5.0, day.rateUp!!.avg!!, 0.0)
    }

    @Test
    fun statsEntities_builds_request() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"total":1,"entities":[{"entity_id":"light.a","friendly_name":null,"domain":"light",
                "availability_pct":97.5,"outage_count":2,"longest_outage_s":60,"currently_down":true}]}""",
            ),
        )
        val ok = api().statsEntities(60, limit = 500) as ApiResult.Ok
        assertEquals("/stats/entities?days=60&limit=500&offset=0", server.takeRequest().path)
        assertTrue(ok.value.entities.single().currentlyDown)
    }

    @Test
    fun statsEntity_encodes_id_parses_outages_and_404_is_NotFound() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """{"entity_id":"switch.prise_bureau","friendly_name":"Prise","availability_pct":99.0,"observed_pct":100.0,
                "outages":[{"started_at":"2026-12-10T08:00:00Z","ended_at":null,"end_reason":null}],"daily":[]}""",
            ),
        )
        val ok = api().statsEntity("switch.prise_bureau", 60) as ApiResult.Ok
        assertEquals("/stats/entities/switch.prise_bureau?days=60", server.takeRequest().path)
        assertNull(ok.value.outages.single().endedAt)

        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"entity_id":"a/b"}"""))
        api().statsEntity("a/b", 7)
        assertEquals("/stats/entities/a%2Fb?days=7", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"error":"entity_not_found"}"""))
        assertEquals(ApiResult.NotFound, api().statsEntity("nope.x", 7))
    }

    @Test
    fun stats_401_unauthorized_bad_json_and_dead_server_unreachable() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(ApiResult.Unauthorized, api().statsBox(7))
        server.enqueue(MockResponse().setBody("not json"))
        assertEquals(ApiResult.Unreachable, api().statsBox(7))
        server.shutdown()
        assertEquals(ApiResult.Unreachable, api().statsComponents(7))
    }
}
