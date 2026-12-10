package fr.maison.reseau

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private lateinit var server: MockWebServer
    private val clock = Clock.fixed(Instant.parse("2026-12-10T08:00:00Z"), ZoneOffset.UTC)
    private val body = """{"generated_at":"2026-12-10T08:00:00+00:00","components":[
        {"id":"freebox","label":"Freebox","ok":true,"detail":null,
         "metrics":{"down_mbps":812,"up_mbps":590},"checked_at":"2026-12-10T08:00:00+00:00"}]}"""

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

    private fun vm() = MainViewModel(AgentApi(server.url("/").toString(), "secret"), clock)

    @Test
    fun starts_loading_then_refresh_gives_data() = runTest {
        server.enqueue(MockResponse().setBody(body))
        val vm = vm()
        assertEquals(MainUiState.Loading, vm.state.value)
        vm.refresh().join()
        val s = vm.state.value as MainUiState.Data
        assertEquals("freebox", s.status.components.single().id)
    }

    @Test
    fun refresh_maps_Unreachable_to_Unreachable_state() = runTest {
        server.enqueue(MockResponse().setResponseCode(500))
        val vm = vm()
        vm.refresh().join()
        val s = vm.state.value as MainUiState.Unreachable
        assertNull(s.lastKnown)
    }

    @Test
    fun refresh_maps_Unauthorized_to_its_own_state() = runTest {
        server.enqueue(MockResponse().setResponseCode(401))
        val vm = vm()
        vm.refresh().join()
        assertEquals(MainUiState.Unauthorized, vm.state.value)
    }

    @Test
    fun unreachable_after_success_carries_lastKnown() = runTest {
        server.enqueue(MockResponse().setBody(body))
        server.enqueue(MockResponse().setResponseCode(503))
        val vm = vm()
        vm.refresh().join()
        val first = (vm.state.value as MainUiState.Data).status
        vm.refresh().join()
        val s = vm.state.value as MainUiState.Unreachable
        assertEquals(first, s.lastKnown)
        assertTrue(s.lastKnown != null)
    }

    @Test
    fun refresh_while_in_flight_returns_same_job_and_issues_one_request() = runTest {
        server.enqueue(MockResponse().setBody(body).setBodyDelay(500, java.util.concurrent.TimeUnit.MILLISECONDS))
        server.enqueue(MockResponse().setResponseCode(503))
        val vm = vm()
        val first = vm.refresh()
        val second = vm.refresh()
        assertTrue(first === second)
        first.join()
        assertEquals(1, server.requestCount)
        assertTrue(vm.state.value is MainUiState.Data)
    }
}
