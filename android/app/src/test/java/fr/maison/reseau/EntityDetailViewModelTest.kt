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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntityDetailViewModelTest {
    private class Fake(var result: ApiResult<EntityDetailStats>) : StatsSource {
        val calls = mutableListOf<Pair<String, Int>>()
        override suspend fun statsComponents(days: Int): ApiResult<ComponentsStats> = ApiResult.Unreachable
        override suspend fun statsBox(days: Int): ApiResult<BoxStats> = ApiResult.Unreachable
        override suspend fun statsEntities(days: Int, limit: Int, offset: Int): ApiResult<EntitiesStats> =
            ApiResult.Unreachable
        override suspend fun statsEntity(entityId: String, days: Int): ApiResult<EntityDetailStats> {
            calls += entityId to days
            return result
        }
    }

    private val entity = Entity("switch.prise", "switch", "on", "Prise", null, "2026-12-10T08:00:00Z", JsonObject(emptyMap()))
    private val clock = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun outage(start: String, end: String?, reason: String? = null) = Outage(start, end, reason)

    @Test
    fun ok_exposes_stats_sorted_most_recent_first_with_ongoing_outage_and_totals() = runTest {
        val outages = listOf(
            outage("2026-12-01T10:00:00Z", "2026-12-01T11:00:00Z", "recovered"),
            outage("2026-12-10T10:00:00Z", null),
            outage("2026-12-05T10:00:00Z", "2026-12-05T10:30:00Z", "agent_stopped"),
        )
        val api = Fake(ApiResult.Ok(EntityDetailStats(availabilityPct = 94.2, outages = outages)))
        val vm = EntityDetailViewModel(api, entity, clock)
        assertEquals(StatsPart.Loading, vm.state.value.stats)
        vm.load().join()
        assertEquals(listOf("switch.prise" to 60), api.calls)
        val d = vm.state.value.stats as StatsPart.Data
        assertEquals(94.2, d.availabilityPct!!, 0.0)
        assertEquals(listOf("2026-12-10T10:00:00Z", "2026-12-05T10:00:00Z", "2026-12-01T10:00:00Z"), d.outages.map { it.outage.startedAt })
        assertTrue(d.outages[0].ongoing)
        assertEquals(7_200L, d.outages[0].durationS)
        assertEquals(3, d.outageCount)
        assertEquals(7_200L + 1_800L + 3_600L, d.totalDowntimeS)
    }

    @Test
    fun list_is_limited_to_the_10_most_recent_but_count_covers_all() = runTest {
        val outages = (1..12).map { outage("2026-11-%02dT10:00:00Z".format(it), "2026-11-%02dT11:00:00Z".format(it)) }
        val vm = EntityDetailViewModel(Fake(ApiResult.Ok(EntityDetailStats(outages = outages))), entity, clock)
        vm.load().join()
        val d = vm.state.value.stats as StatsPart.Data
        assertEquals(10, d.outages.size)
        assertEquals(12, d.outageCount)
        assertEquals("2026-11-12T10:00:00Z", d.outages.first().outage.startedAt)
    }

    @Test
    fun unreachable_hides_stats_and_not_found_is_reported_and_the_entity_is_kept() = runTest {
        for ((r, expected) in listOf(ApiResult.NotFound to StatsPart.NotFound, ApiResult.Unreachable to StatsPart.Absent)) {
            val vm = EntityDetailViewModel(Fake(r), entity, clock)
            vm.load().join()
            assertEquals(expected, vm.state.value.stats)
            assertEquals(entity, vm.state.value.entity)
        }
    }

    @Test
    fun unauthorized_is_reported_and_reload_fetches_again() = runTest {
        val api = Fake(ApiResult.Unauthorized)
        val vm = EntityDetailViewModel(api, entity, clock)
        vm.load().join()
        assertEquals(StatsPart.Unauthorized, vm.state.value.stats)
        api.result = ApiResult.Ok(EntityDetailStats(availabilityPct = 99.0))
        vm.reload().join()
        assertEquals(2, api.calls.size)
        assertTrue(vm.state.value.stats is StatsPart.Data)
    }

    @Test
    fun end_reasons_are_translated() {
        assertEquals("revenue", endReasonText("recovered"))
        assertEquals("agent arrêté pendant la coupure", endReasonText("agent_stopped"))
        assertEquals("entité supprimée", endReasonText("entity_removed"))
        assertEquals("weird", endReasonText("weird"))
        assertNull(endReasonText(null))
    }
}
