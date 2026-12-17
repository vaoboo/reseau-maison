package fr.maison.reseau

import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * VAO-91 : « Sans pièce » doit partir chez l'agent comme un null explicite.
 * L'agent fusionne les clés présentes : une clé omise garde l'ancienne pièce.
 */
class NetworkProfileWriteTest {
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

    private fun api() = AgentApi(server.url("/").toString(), "secret", OkHttpClient())
    private val mac = "AA:BB:CC:DD:EE:01"

    @Test
    fun no_room_is_sent_as_an_explicit_null() = runTest {
        server.enqueue(MockResponse().setBody("""{"mac":"$mac","icon":"camera","room":null}"""))
        api().putNetworkDevice(mac, NetworkProfileBody(icon = "camera", room = null))
        val body = server.takeRequest().body.readUtf8()
        assertTrue("room doit être envoyé à null pour effacer la pièce, corps : $body", body.contains("\"room\":null"))
    }

    @Test
    fun cleared_name_and_link_are_sent_as_explicit_nulls() = runTest {
        server.enqueue(MockResponse().setBody("""{"mac":"$mac"}"""))
        api().putNetworkDevice(mac, NetworkProfileBody(icon = "router", customName = null, customLink = null))
        val body = server.takeRequest().body.readUtf8()
        assertTrue("custom_name doit être envoyé à null, corps : $body", body.contains("\"custom_name\":null"))
        assertTrue("custom_link doit être envoyé à null, corps : $body", body.contains("\"custom_link\":null"))
    }
}
