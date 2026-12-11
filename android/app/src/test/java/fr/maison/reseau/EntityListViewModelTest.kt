package fr.maison.reseau

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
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
    private val statsBody = """{"total":1,"entities":[{"entity_id":"light.a","domain":"light",
        "availability_pct":98.5,"outage_count":1,"longest_outage_s":60,"currently_down":false}]}"""

    // Routes by path: the two calls run in parallel, so request order is not deterministic.
    private var entitiesResponse = { MockResponse().setBody(body) }
    private var statsResponse = { MockResponse().setBody(statsBody) }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path!!.startsWith("/stats/entities")) statsResponse() else entitiesResponse()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
        Dispatchers.resetMain()
    }

    private fun vm() = EntityListViewModel(AgentApi(server.url("/").toString(), "secret"))

    @Test
    fun data_carries_devices_known_false_for_an_old_agent_and_true_when_sent() = runTest {
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(false, (vm.state.value as EntityListState.Data).devicesKnown)
        entitiesResponse = { MockResponse().setBody(body.replace("{\"entities\"", "{\"devices_known\":true,\"entities\"")) }
        vm.loadForOpening(2).join()
        assertEquals(true, (vm.state.value as EntityListState.Data).devicesKnown)
    }

    @Test
    fun loadForOpening_loads_both_calls_once_per_opening_and_merges_availability() = runTest {
        val vm = vm()
        assertEquals(EntityListState.Loading, vm.state.value)
        vm.loadForOpening(1).join()
        vm.loadForOpening(1).join() // same opening (e.g. after rotation): no reload
        val r = (vm.state.value as EntityListState.Data).rows.single()
        assertEquals("light.a", r.entity.entityId)
        assertEquals(98.5, r.availabilityPct!!, 0.0)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun stats_failure_keeps_data_without_availability() = runTest {
        statsResponse = { MockResponse().setResponseCode(404) }
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(null, (vm.state.value as EntityListState.Data).rows.single().availabilityPct)
        statsResponse = { MockResponse().setResponseCode(500) }
        vm.loadForOpening(2).join()
        assertEquals(null, (vm.state.value as EntityListState.Data).rows.single().availabilityPct)
    }

    @Test
    fun a_new_opening_clears_the_search_but_the_same_opening_keeps_it() = runTest {
        val vm = vm()
        vm.loadForOpening(1).join()
        vm.setQuery("lampe")
        vm.loadForOpening(1).join()  // back from Detail: same opening
        assertEquals("lampe", vm.query.value)
        vm.loadForOpening(2).join()  // opened from another tab
        assertEquals("", vm.query.value)
    }

    @Test
    fun a_new_opening_forces_a_fresh_load_and_resets_the_filter() = runTest {
        entitiesResponse = { MockResponse().setResponseCode(500) }
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.Unreachable, vm.state.value)
        entitiesResponse = { MockResponse().setBody(body) }
        vm.setFilter(EntityFilter(Availability.Available, "light"))
        vm.loadForOpening(2).join()
        assertTrue(vm.state.value is EntityListState.Data)
        // V3.4 (VAO-6): every opening starts on "Indisponibles", without type.
        assertEquals(EntityFilter.Unavailable, vm.filter.value)
    }

    @Test
    fun the_list_starts_on_unavailable_and_back_from_detail_keeps_chips_and_search() = runTest {
        val vm = vm()
        assertEquals(EntityFilter.Unavailable, vm.filter.value)
        vm.loadForOpening(1).join()
        assertEquals(OPENING_FILTER, vm.filter.value)
        vm.setFilter(EntityFilter(Availability.Available, "light"))
        vm.setQuery("lampe")
        vm.loadForOpening(1).join()  // back from Detail, rotation: same opening
        assertEquals(EntityFilter(Availability.Available, "light"), vm.filter.value)
        assertEquals("lampe", vm.query.value)
    }

    @Test
    fun an_opening_can_start_on_the_unavailable_filter() = runTest {
        val vm = vm()
        vm.loadForOpening(1, EntityFilter.Unavailable).join()
        assertEquals(EntityFilter.Unavailable, vm.filter.value)
        vm.setFilter(EntityFilter.All)
        vm.loadForOpening(1, EntityFilter.Unavailable).join()  // same opening: the user's choice stays
        assertEquals(EntityFilter.All, vm.filter.value)
    }

    @Test
    fun ha_503_maps_to_HaUnavailable_state() = runTest {
        entitiesResponse = { MockResponse().setResponseCode(503) }
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.HaUnavailable, vm.state.value)
    }

    @Test
    fun errors_are_mapped_and_retry_reloads() = runTest {
        entitiesResponse = { MockResponse().setResponseCode(500) }
        val vm = vm()
        vm.loadForOpening(1).join()
        assertEquals(EntityListState.Unreachable, vm.state.value)
        entitiesResponse = { MockResponse().setResponseCode(401) }
        vm.retry().join()
        assertEquals(EntityListState.Unauthorized, vm.state.value)
        entitiesResponse = { MockResponse().setBody(body) }
        vm.retry().join()
        assertTrue(vm.state.value is EntityListState.Data)
    }

    @Test
    fun query_and_filter_are_kept_and_combine() {
        val vm = vm()
        vm.setQuery("abc")
        vm.setFilter(EntityFilter(type = "light"))
        assertEquals("abc", vm.query.value)
        assertEquals(EntityFilter(type = "light"), vm.filter.value)
    }
}
