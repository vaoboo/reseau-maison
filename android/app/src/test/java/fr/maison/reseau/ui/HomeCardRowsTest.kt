package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * VAO-57 (périmètre VAO-59) : la carte unique « Appareils » contient, dans l'ordre,
 * les quatre rangées d'infrastructure, la rangée Scan, puis « Appareils suivis » en dernier.
 * Aucune carte séparée pour le réseau.
 */
class HomeCardRowsTest {
    private fun c(id: String, ok: Boolean = true) =
        ComponentStatus(id, id, ok, null, emptyMap(), "2026-12-11T09:00:00+00:00")

    private fun status(vararg comps: ComponentStatus) =
        StatusResponse("2026-12-11T09:00:00+00:00", comps.toList())

    private fun rowIds(rows: List<HomeCardRow>): List<String> = rows.map {
        when (it) {
            is HomeCardRow.Infra -> it.component.id
            HomeCardRow.Scan -> "scan"
            HomeCardRow.Followed -> "followed"
        }
    }

    @Test
    fun scanRowSitsBetweenInfrastructureAndFollowedDevices() {
        val s = status(c("agent"), c("tapo"), c("home_assistant"), c("freebox"), c("ha:device.1"))
        assertEquals(
            listOf("freebox", "home_assistant", "tapo", "agent", "scan", "followed"),
            rowIds(homeCardRows(homeDevicesSection(s))),
        )
    }

    @Test
    fun scanRowAppearsExactlyOnce_evenWithoutData() {
        val rows = homeCardRows(homeDevicesSection(null))
        assertEquals(
            listOf("freebox", "home_assistant", "tapo", "agent", "scan", "followed"),
            rowIds(rows),
        )
        assertEquals(1, rows.count { it == HomeCardRow.Scan })
    }

    @Test
    fun followedDevicesRowIsLast() {
        val s = status(c("freebox"), c("meross:plug", ok = false))
        val rows = homeCardRows(homeDevicesSection(s))
        assertEquals(HomeCardRow.Followed, rows.last())
    }
}
