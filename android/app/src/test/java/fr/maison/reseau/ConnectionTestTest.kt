package fr.maison.reseau

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** testConnection against a fake agent (MockWebServer): one GET /status, nothing written. */
class ConnectionTestTest {
    private lateinit var server: MockWebServer

    @Before fun setUp() { server = MockWebServer(); server.start() }

    @After fun tearDown() { server.shutdown() }

    private fun api() = AgentApi(
        server.url("/").toString(),
        "secret",
        OkHttpClient.Builder().readTimeout(1, TimeUnit.SECONDS).callTimeout(2, TimeUnit.SECONDS).build(),
    )

    @Test fun ok_when_status_answers_200() = runTest {
        server.enqueue(MockResponse().setBody("""{"generated_at":"2026-12-11T10:00:00+01:00","components":[]}"""))
        val r = testConnection(api())
        assertEquals(ConnectionTestResult.Ok, r)
        assertEquals("Agent joint, jeton accepté", r.message)
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/status", req.path)
        assertEquals(1, server.requestCount)
    }

    @Test fun unauthorized_on_401() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"unauthorized"}"""))
        val r = testConnection(api())
        assertEquals(ConnectionTestResult.Unauthorized, r)
        assertEquals("Jeton refusé", r.message)
    }

    @Test fun unreachable_on_network_error() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val r = testConnection(api())
        assertEquals(ConnectionTestResult.Unreachable, r)
        assertEquals("Agent injoignable à cette adresse", r.message)
    }

    @Test fun bad_response_on_invalid_json_or_unexpected_code() = runTest {
        server.enqueue(MockResponse().setBody("not json"))
        assertEquals(ConnectionTestResult.BadResponse, testConnection(api()))
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(ConnectionTestResult.BadResponse, testConnection(api()))
        assertEquals("Réponse inattendue : est-ce bien l'agent ?", ConnectionTestResult.BadResponse.message)
    }
}
