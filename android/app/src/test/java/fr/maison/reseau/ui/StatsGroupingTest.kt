package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StatsGroupingTest {
    private fun c(id: String, pct: Double? = 100.0) = ComponentStats(id, id, pct)

    @Test
    fun infrastructureComesFirstInAFixedOrder() {
        val groups = groupStatsComponents(listOf(
            c("ha:device"), c("agent"), c("tapo"), c("home_assistant"), c("meross:plug"), c("freebox"),
        ))
        assertEquals(listOf("freebox", "home_assistant", "tapo", "agent"), groups.infrastructure.map { it.id })
        assertEquals(listOf("ha:device", "meross:plug"), groups.devices.map { it.id })
    }

    @Test
    fun networkComponentsAreNotInTheDevicesGroup() {
        val groups = groupStatsComponents(listOf(c("freebox"), c("network"), c("net:aa:bb")))
        assertEquals(1, groups.infrastructure.size)
        assertNull(groups.devices.firstOrNull())
    }

    @Test
    fun groupPercentageIgnoresUnmeasuredComponents() {
        assertEquals(97, devicesGroupPct(listOf(c("ha:a", 96.4), c("ha:b", 98.6), c("ha:c", null))))
        assertNull(devicesGroupPct(emptyList()))
    }

    @Test
    fun groupLabelUsesStrings() {
        assertEquals("Appareils · 3 · 97 %", devicesGroupLabel(3, 97, "Appareils · %1\$d · %2\$d %%"))
    }
}
