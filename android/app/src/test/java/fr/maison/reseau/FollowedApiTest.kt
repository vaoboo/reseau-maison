package fr.maison.reseau

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** VAO-76 : client GET/PUT /followed (en-tête X-Device-Id, corps JSON trié). */
class FollowedApiTest {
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

    private fun api() = AgentApi(server.url("/").toString(), "secret")

    @Test
    fun followed_reads_the_selection_with_the_device_header() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"device_id":"dev-1","entity_ids":["light.a"]}"""),
        )
        val r = api().followed("dev-1") as ApiResult.Ok
        assertEquals(listOf("light.a"), r.value.entityIds)
        val req = server.takeRequest()
        assertEquals("/followed", req.path)
        assertEquals("Bearer secret", req.getHeader("Authorization"))
        assertEquals("dev-1", req.getHeader("X-Device-Id"))
    }

    @Test
    fun put_followed_sends_the_sorted_selection() = runTest {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"device_id":"dev-1","entity_ids":["light.a","light.b"]}"""),
        )
        val r = api().putFollowed("dev-1", setOf("light.b", "light.a")) as ApiResult.Ok
        assertEquals(listOf("light.a", "light.b"), r.value.entityIds)
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("""{"entity_ids":["light.a","light.b"]}""", req.body.readUtf8())
        assertEquals("dev-1", req.getHeader("X-Device-Id"))
    }

    @Test
    fun followed_404_is_not_found_like_an_old_agent() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        assertEquals(ApiResult.NotFound, api().followed("dev-1"))
    }

    @Test
    fun followed_401_is_unauthorized() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        assertEquals(ApiResult.Unauthorized, api().followed("dev-1"))
    }

    @Test
    fun followed_network_error_is_unreachable() = runTest {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        assertEquals(ApiResult.Unreachable, api().followed("dev-1"))
    }
}
