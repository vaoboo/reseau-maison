package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import org.junit.Assert.assertEquals
import org.junit.Test

class DevicesModelTest {
    private fun c(id: String, label: String = id, ok: Boolean = true) =
        ComponentStatus(id, label, ok, null, emptyMap(), "2026-12-10T13:02:00+00:00")
    private fun status(vararg comps: ComponentStatus) = StatusResponse("2026-12-10T13:02:00+00:00", comps.toList())

    @Test
    fun groupsAreOrderedAndOnlyContainFollowedDevices() {
        val s = status(
            c("tapo"), c("network"), c("net:aa:bb"),
            c("meross:plug", "Prise"),
            c("ha:light.kitchen", "Cuisine", ok = false),
            c("ha:camera.entrance", "Entrée"),
        )
        val groups = followedDeviceGroups(s)
        assertEquals(listOf(DeviceKind.HomeAssistant, DeviceKind.Meross), groups.map { it.kind })
        assertEquals(listOf("Cuisine", "Entrée"), groups[0].rows.map { it.displayName })
        assertEquals(listOf("Prise"), groups[1].rows.map { it.displayName })
    }

    @Test
    fun emptyStatusGivesNoGroup() {
        assertEquals(emptyList<DeviceGroupUi>(), followedDeviceGroups(null))
    }

    @Test
    fun unavailableFilterKeepsOnlyDownDevices() {
        val s = status(c("ha:a", "A"), c("ha:b", "B", ok = false), c("meross:p", "P", ok = false))
        val groups = followedDeviceGroups(s, unavailableOnly = true)
        assertEquals(2, groups.size)
        assertEquals(listOf("B"), groups[0].rows.map { it.displayName })
        assertEquals(1, groups[1].rows.size)
    }
}
