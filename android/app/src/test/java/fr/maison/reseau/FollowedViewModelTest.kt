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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FollowedViewModelTest {
    private class Fake : FollowedSource {
        var read: ApiResult<FollowedResponse> = ApiResult.Ok(FollowedResponse("dev-1", emptyList()))
        var write: ApiResult<FollowedResponse> = ApiResult.Ok(FollowedResponse("dev-1", emptyList()))
        val puts = mutableListOf<Set<String>>()

        override suspend fun followed(deviceId: String): ApiResult<FollowedResponse> = read

        override suspend fun putFollowed(deviceId: String, entityIds: Set<String>): ApiResult<FollowedResponse> {
            puts += entityIds
            val w = write
            return if (w is ApiResult.Ok) ApiResult.Ok(w.value.copy(entityIds = entityIds.sorted())) else w
        }
    }

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun load_fills_the_selection_from_the_agent() = runTest {
        val api = Fake().apply { read = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a"))) }
        val vm = FollowedViewModel(api, "dev-1")
        vm.load()
        advanceUntilIdle()
        assertEquals(setOf("light.a"), vm.state.value.ids)
    }

    @Test
    fun load_not_found_marks_failed() = runTest {
        val vm = FollowedViewModel(Fake().apply { read = ApiResult.NotFound }, "dev-1")
        vm.load()
        advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        assertEquals(null, vm.state.value.ids)
    }

    @Test
    fun toggle_success_updates_the_selection() = runTest {
        val api = Fake().apply { read = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a"))) }
        val vm = FollowedViewModel(api, "dev-1")
        vm.load()
        advanceUntilIdle()
        vm.toggle("light.b")
        advanceUntilIdle()
        assertEquals(setOf("light.a", "light.b"), vm.state.value.ids)
        assertEquals(listOf(setOf("light.a", "light.b")), api.puts)
    }

    @Test
    fun toggle_failure_keeps_the_selection_and_sets_failed() = runTest {
        val api = Fake().apply {
            read = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a")))
            write = ApiResult.Unreachable
        }
        val vm = FollowedViewModel(api, "dev-1")
        vm.load()
        advanceUntilIdle()
        vm.toggle("light.b")
        advanceUntilIdle()
        assertEquals(setOf("light.a"), vm.state.value.ids) // inchangée tant que l'agent n'a pas confirmé
        assertTrue(vm.state.value.failed)
        assertFalse(vm.state.value.saving)
        assertEquals(setOf("light.a", "light.b"), vm.state.value.pending)
    }

    @Test
    fun retry_replays_the_pending_selection() = runTest {        val api = Fake().apply {
            read = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a")))
            write = ApiResult.Unreachable
        }
        val vm = FollowedViewModel(api, "dev-1")
        vm.load()
        advanceUntilIdle()
        vm.toggle("light.b")
        advanceUntilIdle()
        api.write = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a", "light.b")))
        vm.retry()
        advanceUntilIdle()
        assertEquals(setOf("light.a", "light.b"), vm.state.value.ids)
        assertFalse(vm.state.value.failed)
    }

    @Test
    fun load_failure_can_be_retried() = runTest {
        // Revue finale (Important 1) : un échec de chargement ne doit pas être définitif.
        val api = Fake().apply { read = ApiResult.NotFound }
        val vm = FollowedViewModel(api, "dev-1")
        vm.load()
        advanceUntilIdle()
        assertTrue(vm.state.value.failed)
        api.read = ApiResult.Ok(FollowedResponse("dev-1", listOf("light.a")))
        vm.retry()
        advanceUntilIdle()
        assertEquals(setOf("light.a"), vm.state.value.ids)
        assertFalse(vm.state.value.failed)
    }
}
