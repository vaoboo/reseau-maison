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
        val list = (api().entities() as ApiResult.Ok).value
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
    fun entities_empty_list_is_Ok() = runTest {
        server.enqueue(MockResponse().setBody("""{"generated_at":"t","entities":[]}"""))
        assertEquals(emptyList<Entity>(), (api().entities() as ApiResult.Ok).value)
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
}
