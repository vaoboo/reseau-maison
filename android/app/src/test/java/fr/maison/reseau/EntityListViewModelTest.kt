package fr.maison.reseau

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntityListViewModelTest {
    private lateinit var server: MockWebServer
    private val body = """{"entities":[{"entity_id":"light.a","domain":"light","state":"on",
        "friendly_name":null,"unit":null,"last_changed":"2026-12-10T08:00:00+00:00","attributes":{}}]}"""

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun vm() = EntityListViewModel(AgentApi(server.url("/").toString(), "secret"))

    @Test
    fun loadForOpening_loads_once_per_opening_number() = runTest {
        server.enqueue(MockResponse().setBody(body))
        val vm = vm()
        assertEquals(EntityListState.Loading, vm.state.value)
        vm.loadForOpening(1).join()
        vm.loadForOpening(1).join() // same opening (e.g. after rotation): no reload
        val s = vm.state.value as EntityListState.Data
        assertEquals("light.a", s.entities.single().entityId)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun a_new_opening_forces_a_fresh_load_even_after_an_old_result() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.Unreachable, vm.state.value)
        server.enqueue(MockResponse().setBody(body))
        vm.loadForOpening(2).join()
        assertTrue(vm.state.value is EntityListState.Data)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun ha_503_maps_to_HaUnavailable_state() = runTest {
        server.enqueue(MockResponse().setResponseCode(503))
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.HaUnavailable, vm.state.value)
    }

    @Test
    fun errors_are_mapped_and_retry_reloads() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.Unreachable, vm.state.value)
        server.enqueue(MockResponse().setResponseCode(401))
        vm.retry().join()
        assertEquals(EntityListState.Unauthorized, vm.state.value)
        server.enqueue(MockResponse().setBody(body))
        vm.retry().join()
        assertTrue(vm.state.value is EntityListState.Data)
        assertEquals(3, server.requestCount)
    }

    @Test
    fun query_is_kept_in_the_view_model() {
        val vm = vm()
        vm.setQuery("abc")
        assertEquals("abc", vm.query.value)
    }
}
