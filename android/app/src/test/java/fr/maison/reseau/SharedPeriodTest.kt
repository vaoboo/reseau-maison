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
import kotlinx.serialization.json.JsonObject
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** VAO-26 : la période choisie dans Statistiques est portée par la navigation et part aux trois écrans. */
@OptIn(ExperimentalCoroutinesApi::class)
class SharedPeriodTest {
    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class FakeStats : StatsSource {
        val componentCalls = mutableListOf<Int>()

        override suspend fun statsComponents(days: Int): ApiResult<ComponentsStats> {
            componentCalls += days
            return ApiResult.Ok(ComponentsStats("t", days))
        }

        override suspend fun statsBox(days: Int): ApiResult<BoxStats> = ApiResult.Ok(BoxStats(days))
        override suspend fun statsEntities(days: Int, limit: Int, offset: Int): ApiResult<EntitiesStats> = ApiResult.Unreachable
        override suspend fun statsEntity(entityId: String, days: Int): ApiResult<EntityDetailStats> = ApiResult.Unreachable
    }

    @Test
    fun stats_refresh_takes_the_shared_period() = runTest {
        val f = FakeStats()
        val vm = StatsViewModel(f)
        vm.refresh(30).join()
        assertEquals(30, vm.selectedPeriod.value)
        assertEquals(listOf(30), f.componentCalls)
        assertEquals(30, (vm.uiState.value as StatsUiState.Data).period)
    }

    private class FakeDetail : StatsSource {
        val calls = mutableListOf<Pair<String, Int>>()

        override suspend fun statsComponents(days: Int): ApiResult<ComponentsStats> = ApiResult.Unreachable
        override suspend fun statsBox(days: Int): ApiResult<BoxStats> = ApiResult.Unreachable
        override suspend fun statsEntities(days: Int, limit: Int, offset: Int): ApiResult<EntitiesStats> = ApiResult.Unreachable
        override suspend fun statsEntity(entityId: String, days: Int): ApiResult<EntityDetailStats> {
            calls += entityId to days
            return ApiResult.Ok(EntityDetailStats(availabilityPct = 99.0))
        }
    }

    @Test
    fun detail_asks_stats_with_the_shared_period() = runTest {
        val api = FakeDetail()
        val entity = Entity("switch.prise", "switch", "on", "Prise", null, "2026-12-10T08:00:00Z", JsonObject(emptyMap()))
        val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)
        EntityDetailViewModel(api, entity, clock, days = 30).load().join()
        assertEquals(listOf("switch.prise" to 30), api.calls)
    }

    @Test
    fun entity_list_asks_stats_with_the_shared_period() = runTest {
        val server = MockWebServer()
        // Both bodies parse under either route (unknown keys are ignored, missing ones have defaults).
        server.enqueue(MockResponse().setBody("""{"entities":[]}"""))
        server.enqueue(MockResponse().setBody("""{"total":0,"entities":[]}"""))
        server.start()
        try {
            val vm = EntityListViewModel(AgentApi(server.url("/").toString(), "secret"))
            vm.loadForOpening(1, days = 30).join()
            // takeRequest reads the recorded requests safely (the calls run in parallel, order is free).
            val paths = listOf(server.takeRequest().path!!, server.takeRequest().path!!)
            val statsPath = paths.first { it.startsWith("/stats/entities") }
            assertTrue(statsPath, statsPath.contains("days=30"))
        } finally {
            server.shutdown()
        }
    }
}
