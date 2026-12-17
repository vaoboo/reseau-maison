package fr.maison.reseau

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** VAO-90 : PUT /network/devices/{mac} et GET /stats/components/{id} du client. */
class NetworkWriteApiTest {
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

    private fun api(client: OkHttpClient = OkHttpClient()) =
        AgentApi(server.url("/").toString(), "secret", client)

    private val mac = "AA:BB:CC:DD:EE:01"

    @Test
    fun put_sends_the_body_and_reads_the_profile() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"mac":"AA:BB:CC:DD:EE:01","custom_name":"Caméra","icon":"camera","room":"jardin","custom_link":"wired"}"""))
        val ok = api().putNetworkDevice(mac,
            NetworkProfileBody(customName = "Caméra", icon = "camera", room = "jardin", customLink = "wired")) as ApiResult.Ok
        assertEquals("camera", ok.value.icon)
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("/network/devices/AA:BB:CC:DD:EE:01", req.path)
        assertEquals("""{"custom_name":"Caméra","icon":"camera","room":"jardin","custom_link":"wired"}""", req.body.readUtf8())
    }

    @Test
    fun put_401_is_unauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(ApiResult.Unauthorized, api().putNetworkDevice(mac, NetworkProfileBody(room = "salon")))
    }

    @Test
    fun put_404_is_not_found() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(ApiResult.NotFound, api().putNetworkDevice(mac, NetworkProfileBody(room = "salon")))
    }

    @Test
    fun put_network_error_is_unreachable() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(ApiResult.Unreachable, api().putNetworkDevice(mac, NetworkProfileBody(room = "salon")))
    }

    @Test
    fun stats_component_keeps_the_colons_and_reads_outages_and_days() = runTest {
        server.enqueue(MockResponse().setBody(
            """{"id":"net:AA:BB:CC:DD:EE:01","label":"Cam","availability_pct":96.0,"observed_pct":100.0,
                "outages":[{"started_at":"2026-12-17T08:00:00Z","ended_at":null,"end_reason":null}],
                "daily":[{"date":"2026-12-16","availability_pct":100.0}]}"""))
        val ok = api().statsComponent("net:AA:BB:CC:DD:EE:01", 30) as ApiResult.Ok
        assertEquals("/stats/components/net:AA:BB:CC:DD:EE:01?days=30", server.takeRequest().path)
        assertEquals(1, ok.value.outages.size); assertEquals(1, ok.value.daily.size)
    }

    @Test
    fun stats_component_404_is_not_found() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(ApiResult.NotFound, api().statsComponent("net:AA:BB:CC:DD:EE:01", 30))
    }
}
