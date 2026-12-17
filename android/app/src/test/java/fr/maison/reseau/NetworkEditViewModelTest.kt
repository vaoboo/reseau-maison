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
import org.junit.Before
import org.junit.Test

/** VAO-90 : enregistrement de la personnalisation d'un appareil (jamais deux envois, saisies gardées en échec). */
@OptIn(ExperimentalCoroutinesApi::class)
class NetworkEditViewModelTest {
    private class Fake(var result: ApiResult<NetworkProfile>) : NetworkWriteSource {
        val bodies = mutableListOf<NetworkProfileBody>()
        override suspend fun putNetworkDevice(mac: String, body: NetworkProfileBody): ApiResult<NetworkProfile> {
            bodies += body
            return result
        }
    }

    private val mac = "AA:BB:CC:DD:EE:01"
    private val profile = NetworkProfile(mac, customName = "Caméra", icon = "camera", room = "jardin", customLink = "wired")

    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun save_success_exposes_the_saved_profile() = runTest {
        val vm = NetworkEditViewModel(Fake(ApiResult.Ok(profile)), mac, EditDraft(name = "Caméra"))
        vm.save()
        advanceUntilIdle()
        assertEquals(profile, vm.state.value.saved)
        assertEquals(false, vm.state.value.saving)
    }

    @Test
    fun save_failure_keeps_the_draft_and_sets_unreachable() = runTest {
        val draft = EditDraft(name = "Caméra", room = "jardin")
        val vm = NetworkEditViewModel(Fake(ApiResult.Unreachable), mac, draft)
        vm.save()
        advanceUntilIdle()
        assertEquals(draft, vm.state.value.draft)
        assertEquals(NetworkSaveError.Unreachable, vm.state.value.error)
        assertNull(vm.state.value.saved)
    }

    @Test
    fun save_401_is_unauthorized() = runTest {
        val vm = NetworkEditViewModel(Fake(ApiResult.Unauthorized), mac, EditDraft())
        vm.save()
        advanceUntilIdle()
        assertEquals(NetworkSaveError.Unauthorized, vm.state.value.error)
    }

    @Test
    fun save_404_is_not_found() = runTest {
        val vm = NetworkEditViewModel(Fake(ApiResult.NotFound), mac, EditDraft())
        vm.save()
        advanceUntilIdle()
        assertEquals(NetworkSaveError.NotFound, vm.state.value.error)
    }

    @Test
    fun save_is_ignored_while_saving() = runTest {
        val f = Fake(ApiResult.Ok(profile))
        val vm = NetworkEditViewModel(f, mac, EditDraft())
        vm.save()
        vm.save()
        advanceUntilIdle()
        assertEquals(1, f.bodies.size)
    }

    @Test
    fun retry_replays_the_same_draft() = runTest {
        val f = Fake(ApiResult.Unreachable)
        val vm = NetworkEditViewModel(f, mac, EditDraft(name = "Caméra", icon = "camera"))
        vm.save()
        advanceUntilIdle()
        vm.save()
        advanceUntilIdle()
        assertEquals(2, f.bodies.size)
        assertEquals(f.bodies[0], f.bodies[1])
        assertEquals(NetworkProfileBody(customName = "Caméra", icon = "camera"), f.bodies[0])
    }
}
