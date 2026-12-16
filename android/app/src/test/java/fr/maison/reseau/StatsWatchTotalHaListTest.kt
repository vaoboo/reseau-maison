package fr.maison.reseau

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * VAO-73 : la liste Home Assistant est la source de vérité. Le N du lien « Voir les N entités avec coupure »
 * compte le même ensemble que la puce « Avec coupures · N » : seules les entités encore présentes dans
 * /entities, celles de l'historique seul (renommées ou supprimées) ne sont plus comptées.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsWatchTotalHaListTest {
    private fun st(id: String, outages: Int, pct: Double? = 99.0) =
        EntityStats(entityId = id, availabilityPct = pct, outageCount = outages)

    private fun ha(id: String) = Entity(
        entityId = id,
        domain = id.substringBefore('.'),
        state = "on",
        friendlyName = id,
        unit = null,
        lastChanged = "2026-12-16T00:00:00Z",
        attributes = JsonObject(emptyMap()),
    )

    @Test
    fun renamedOrDeletedEntitiesOfTheHistoryAreNotCounted() {
        val history = listOf(st("light.salon", 2), st("switch.old_name", 3), st("sensor.gone", 1), st("light.ok", 0))
        val haIds = setOf("light.salon", "light.ok")
        assertEquals(1, watchTotalCount(history, haIds))
    }

    @Test
    fun linkAndChipCountTheSameEntitiesOnTheSameData() {
        // Même jeu que la puce : lignes HA fusionnées avec l'historique, comptées par availabilityCounts.
        val haList = listOf(ha("light.a"), ha("switch.b"))
        val history = listOf(st("light.a", 2), st("switch.b", 0), st("sensor.gone", 4))
        val chip = availabilityCounts(mergeAvailability(haList, history), null).withOutage
        assertEquals(1, chip)
        assertEquals(chip, watchTotalCount(history, haList.mapTo(HashSet()) { it.entityId }))
    }

    @Test
    fun withoutTheHaListEveryHistoricalEntityIsKept() {
        // Liste HA illisible (ou agent plus ancien) : comportement d'avant VAO-73, jamais un total à 0.
        val history = listOf(st("a", 1), st("b", 2), st("c", 0))
        assertEquals(2, watchTotalCount(history, null))
    }

    private class Fake : StatsSource {
        var entities: ApiResult<EntitiesStats> = ApiResult.Ok(EntitiesStats())
        var haIds: Set<String>? = null

        override suspend fun statsComponents(days: Int) = ApiResult.Ok(ComponentsStats("t", days))
        override suspend fun statsBox(days: Int) = ApiResult.Ok(BoxStats(days))
        override suspend fun statsEntities(days: Int, limit: Int, offset: Int) = entities
        override suspend fun entityIds(): Set<String>? = haIds
        override suspend fun statsEntity(entityId: String, days: Int) = ApiResult.Unreachable
    }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun statsScreenTotalCrossesTheHistoryWithTheHaListButKeepsEveryWatchRow() = runTest {
        val f = Fake()
        f.entities = ApiResult.Ok(
            EntitiesStats(3, listOf(st("light.a", 2, 99.0), st("switch.b", 3, 98.0), st("sensor.gone", 1, 10.0))),
        )
        f.haIds = setOf("light.a", "switch.b")
        val vm = StatsViewModel(f)
        vm.refresh()
        advanceUntilIdle()
        val d = vm.uiState.value as StatsUiState.Data
        assertEquals(2, d.watchTotal)
        // Pas de régression : la carte À surveiller garde les lignes de l'historique, entité disparue comprise.
        assertEquals(listOf("sensor.gone", "switch.b", "light.a"), d.watch.map { it.entityId })
        assertTrue(d.watch.any { it.entityId == "sensor.gone" })
    }

    @Test
    fun statsScreenTotalFallsBackToTheHistoryWhenTheHaListFails() = runTest {
        val f = Fake()
        f.entities = ApiResult.Ok(EntitiesStats(2, listOf(st("light.a", 2), st("sensor.gone", 1))))
        f.haIds = null
        val vm = StatsViewModel(f)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(2, (vm.uiState.value as StatsUiState.Data).watchTotal)
    }
}
