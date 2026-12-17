package fr.maison.reseau

import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** VAO-90 : détail d'un appareil réseau (présence 30/60 et coupures d'un composant). */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkDetailViewModelTest {
    private class Fake(var result: ApiResult<ComponentDetailStats>) : ComponentStatsSource {
        val calls = mutableListOf<Int>()
        override suspend fun statsComponent(component: String, days: Int): ApiResult<ComponentDetailStats> {
            calls += days
            return result
        }
    }

    private val now = Instant.parse("2026-12-17T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val code = "net:AA:BB:CC:DD:EE:01"

    private fun detail(availability: Double? = 96.0, outages: Int = 1, days: Int = 2) = ComponentDetailStats(
        id = code, label = "Cam", availabilityPct = availability, observedPct = 100.0,
        outages = List(outages) { Outage("2026-12-17T0${it + 8}:00:00Z", "2026-12-17T0${it + 9}:30:00Z", "recovered") },
        daily = List(days) { DayPoint("2026-12-1${it}", 100.0) },
    )

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun load_maps_the_component_detail_to_data() = runTest {
        val vm = NetworkDetailViewModel(Fake(ApiResult.Ok(detail(availability = 96.0, outages = 1, days = 2))), code, clock)
        vm.load()
        advanceUntilIdle()
        val data = vm.state.value.stats as StatsPart.Data
        assertEquals(96.0, data.availabilityPct!!, 0.0)
        assertEquals(1, data.outages.size)
        assertEquals(2, data.daily.size)
    }

    @Test
    fun load_404_is_not_found() = runTest {
        val vm = NetworkDetailViewModel(Fake(ApiResult.NotFound), code, clock)
        vm.load()
        advanceUntilIdle()
        assertEquals(StatsPart.NotFound, vm.state.value.stats)
    }

    @Test
    fun load_401_is_unauthorized() = runTest {
        val vm = NetworkDetailViewModel(Fake(ApiResult.Unauthorized), code, clock)
        vm.load()
        advanceUntilIdle()
        assertEquals(StatsPart.Unauthorized, vm.state.value.stats)
    }

    @Test
    fun select_period_reloads_with_the_new_day_count() = runTest {
        val f = Fake(ApiResult.Ok(detail()))
        val vm = NetworkDetailViewModel(f, code, clock)
        vm.load()
        advanceUntilIdle()
        vm.selectPeriod(30)
        advanceUntilIdle()
        assertEquals(30, vm.state.value.days)
        assertEquals(listOf(60, 30), f.calls)
    }

    @Test
    fun toData_component_sorts_outages_and_computes_durations() {
        val d = ComponentDetailStats(id = code, outages = listOf(
            Outage("2026-12-17T08:00:00Z", "2026-12-17T09:00:00Z", "recovered"),
            Outage("2026-12-17T10:00:00Z", null, null),
        ))
        val data = toData(d, now)
        assertEquals(2, data.outages.size)
        assertEquals(3_600L, data.outages[1].durationS)
        assertEquals(7_200L, data.outages[0].durationS)  // en cours : de 10:00 à now
        assertEquals(10_800L, data.totalDowntimeS)
        assertEquals(true, data.outages[0].ongoing)
    }
}
