package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeDevicesModelTest {
    private fun c(id: String, ok: Boolean = true) = ComponentStatus(id, id, ok, null, emptyMap(), "2026-12-10T13:02:00+00:00")
    private fun status(vararg comps: ComponentStatus) = StatusResponse("2026-12-10T13:02:00+00:00", comps.toList())

    @Test
    fun infrastructureRows_keepTheirFixedOrder() {
        val s = status(c("agent"), c("tapo"), c("home_assistant"), c("freebox"))
        val m = homeDevicesSection(s)
        assertEquals(listOf("freebox", "home_assistant", "tapo", "agent"), m.infrastructure.map { it.id })
        assertTrue(m.followed.isEmpty())
    }

    @Test
    fun followedDevices_areNotShownAsIndividualHomeRows() {
        val s = status(c("freebox"), c("home_assistant"), c("tapo"), c("agent"),
            c("ha:device.1"), c("ha:device.2", ok = false), c("meross:plug", ok = false))
        val m = homeDevicesSection(s)
        assertEquals(4, m.infrastructure.size)
        assertEquals(3, m.followed.size)
        assertEquals(3, m.total)
        assertEquals(1, m.online)
        assertEquals(2, m.offline)
    }

    @Test
    fun networkDevices_areNotPartOfTheDevicesSection() {
        val s = status(c("freebox"), c("home_assistant"), c("tapo"), c("agent"), c("network"), c("net:aa:bb"))
        val m = homeDevicesSection(s)
        assertEquals(0, m.followed.size)
        assertEquals(0, m.total)
    }

    @Test
    fun noData_stillShowsTheFourInfrastructureRows() {
        val m = homeDevicesSection(null)
        assertEquals(listOf("freebox", "home_assistant", "tapo", "agent"), m.infrastructure.map { it.id })
        assertEquals(0, m.total)
        assertEquals(0, m.offline)
    }

    @Test
    fun summaryText_countsOnlyFollowedDevices() {
        val format = "%1\$d en ligne · %2\$d hors ligne"
        assertEquals("1 en ligne · 2 hors ligne", homeDevicesSummary(1, 2, format))
        assertEquals("0 en ligne · 0 hors ligne", homeDevicesSummary(0, 0, format))
    }
}
