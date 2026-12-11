package fr.maison.reseau

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModelTest {
    private class Fake : StatsSource {
        val componentCalls = mutableListOf<Int>()
        val boxCalls = mutableListOf<Int>()
        var components: ApiResult<ComponentsStats> = ApiResult.Ok(ComponentsStats("t", 0))
        var box: (Int) -> ApiResult<BoxStats> = { ApiResult.Ok(BoxStats(it)) }

        override suspend fun statsComponents(days: Int): ApiResult<ComponentsStats> {
            componentCalls += days
            val c = components
            return if (c is ApiResult.Ok) ApiResult.Ok(c.value.copy(days = days)) else c
        }

        override suspend fun statsBox(days: Int): ApiResult<BoxStats> {
            boxCalls += days
            return box(days)
        }

        val entityCalls = mutableListOf<Int>()
        var entities: ApiResult<EntitiesStats> = ApiResult.Unreachable

        override suspend fun statsEntities(days: Int, limit: Int, offset: Int): ApiResult<EntitiesStats> {
            entityCalls += days
            return entities
        }

        override suspend fun statsEntity(entityId: String, days: Int): ApiResult<EntityDetailStats> =
            ApiResult.Unreachable
    }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun starts_loading_then_data_with_period_60() = runTest {
        val vm = StatsViewModel(Fake())
        assertEquals(StatsUiState.Loading, vm.uiState.value)
        vm.refresh()
        advanceUntilIdle()
        val s = vm.uiState.value as StatsUiState.Data
        assertEquals(60, s.period)
        assertEquals(60, s.components.days)
        assertEquals(60, s.box.days)
    }

    @Test
    fun selectPeriod_refetches_and_keeps_old_content_while_loading() = runTest {
        val f = Fake()
        val vm = StatsViewModel(f)
        vm.refresh(); advanceUntilIdle()
        val old = vm.uiState.value
        vm.selectPeriod(7)
        assertEquals(7, vm.selectedPeriod.value)
        assertEquals(old, vm.uiState.value)
        advanceUntilIdle()
        assertEquals(7, (vm.uiState.value as StatsUiState.Data).period)
        assertEquals(7, f.componentCalls.last())
        assertEquals(listOf(60, 7), f.boxCalls)
    }

    @Test
    fun selectPeriod_ignores_unknown_period() = runTest {
        val f = Fake()
        val vm = StatsViewModel(f)
        vm.selectPeriod(10)
        advanceUntilIdle()
        assertEquals(60, vm.selectedPeriod.value)
        assertTrue(f.componentCalls.isEmpty())
        assertEquals(StatsUiState.Loading, vm.uiState.value)
    }

    @Test
    fun home_kpis_come_from_box_30_and_7_whatever_the_period() = runTest {
        val f = Fake()
        f.box = { d ->
            ApiResult.Ok(
                BoxStats(
                    d,
                    availability = ComponentStats("freebox", availabilityPct = d.toDouble()),
                    speeds = Speeds(summary = SpeedSummary(rateDown = Range(avg = d * 10.0))),
                ),
            )
        }
        val vm = StatsViewModel(f)
        assertNull(vm.homeKpis.value)
        vm.refreshKpis(); advanceUntilIdle()
        assertEquals(HomeKpis(30.0, 70.0), vm.homeKpis.value)
    }

    @Test
    fun home_kpis_line_rate_is_the_7_day_max_of_line_down() = runTest {
        val f = Fake()
        f.box = { d ->
            ApiResult.Ok(BoxStats(d, speeds = Speeds(summary = SpeedSummary(rateDown = Range(avg = 42.0), lineDown = Range(min = 900.0, max = 1000.0)))))
        }
        val vm = StatsViewModel(f)
        vm.refreshKpis(); advanceUntilIdle()
        assertEquals(1000.0, vm.homeKpis.value!!.lineDownMbps7)
        assertEquals(42.0, vm.homeKpis.value!!.avgDownMbps7)
    }

    @Test
    fun home_kpis_without_line_down_from_an_older_agent() = runTest {
        val f = Fake()
        f.box = { d -> ApiResult.Ok(BoxStats(d, speeds = Speeds(summary = SpeedSummary(rateDown = Range(avg = 42.0))))) }
        val vm = StatsViewModel(f)
        vm.refreshKpis(); advanceUntilIdle()
        assertNull(vm.homeKpis.value!!.lineDownMbps7)
        assertEquals(42.0, vm.homeKpis.value!!.avgDownMbps7)
    }

    private fun es(id: String, pct: Double?, outages: Int) = EntityStats(id, availabilityPct = pct, outageCount = outages)

    @Test
    fun watch_list_keeps_unstable_entities_least_available_first() {
        val list = listOf(
            es("switch.b", 98.7, 3), es("switch.a", 98.7, 1), es("light.ok", 100.0, 0), es("sensor.x", null, 4),
            es("plug.c", 91.4, 6), es("e.1", 99.0, 1), es("e.2", 99.5, 1), es("e.3", 99.9, 2),
        )
        assertEquals(listOf("plug.c", "switch.a", "switch.b", "e.1", "e.2"), watchList(list).map { it.entityId })
        assertEquals(listOf("plug.c"), watchList(list, n = 1).map { it.entityId })
        assertTrue(watchList(listOf(es("a", 100.0, 0), es("b", 50.0, 0))).isEmpty())
    }

    @Test
    fun watch_list_is_loaded_with_the_period_and_its_failure_spares_the_other_cards() = runTest {
        val f = Fake()
        f.entities = ApiResult.Ok(EntitiesStats(2, listOf(es("switch.a", 97.0, 2), es("light.b", 100.0, 0))))
        val vm = StatsViewModel(f)
        vm.refresh(); advanceUntilIdle()
        assertEquals(listOf("switch.a"), (vm.uiState.value as StatsUiState.Data).watch.map { it.entityId })
        assertEquals(listOf(60), f.entityCalls)
        f.entities = ApiResult.Unreachable
        vm.selectPeriod(7); advanceUntilIdle()
        val d = vm.uiState.value as StatsUiState.Data
        assertEquals(7, d.period)
        assertTrue(d.watch.isEmpty())
    }

    @Test
    fun error_mapping() = runTest {
        val f = Fake()
        val vm = StatsViewModel(f)
        f.components = ApiResult.NotFound
        vm.refresh(); advanceUntilIdle()
        assertEquals(StatsUiState.Unavailable, vm.uiState.value)
        f.components = ApiResult.Unauthorized
        vm.refresh(); advanceUntilIdle()
        assertEquals(StatsUiState.Unauthorized, vm.uiState.value)
        f.components = ApiResult.Ok(ComponentsStats("t", 0))
        vm.refresh(); advanceUntilIdle()
        val data = vm.uiState.value as StatsUiState.Data
        f.components = ApiResult.Unreachable
        vm.refresh(); advanceUntilIdle()
        assertEquals(StatsUiState.Unreachable(data), vm.uiState.value)
    }

    @Test
    fun kpi_failure_keeps_kpis_and_state() = runTest {
        val f = Fake()
        val vm = StatsViewModel(f)
        vm.refresh(); vm.refreshKpis(); advanceUntilIdle()
        val kpis = vm.homeKpis.value
        f.box = { if (it == 30) ApiResult.Unreachable else ApiResult.Ok(BoxStats(it)) }
        vm.refreshKpis(); advanceUntilIdle()
        assertEquals(kpis, vm.homeKpis.value)
        assertTrue(vm.uiState.value is StatsUiState.Data)
    }

    @Test
    fun simultaneous_refreshes_send_one_series() = runTest {
        val f = Fake()
        val vm = StatsViewModel(f)
        vm.refresh(); vm.refresh()
        advanceUntilIdle()
        assertEquals(1, f.componentCalls.size)
        assertEquals(1, f.boxCalls.size)  // tab refresh never fetches the KPI boxes
    }
}
