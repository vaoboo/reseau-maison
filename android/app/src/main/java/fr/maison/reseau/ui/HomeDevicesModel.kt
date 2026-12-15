package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse

/** The four infrastructure rows, always in this order, in the single "Appareils" card. */
internal val INFRASTRUCTURE_COMPONENT_IDS = listOf("freebox", "home_assistant", "tapo", "agent")

data class HomeDevicesSection(
    val infrastructure: List<ComponentStatus>,
    val followed: List<ComponentStatus>,
    val online: Int,
    val offline: Int,
) {
    val total: Int get() = followed.size
}

/**
 * V3.6: one card with the four infrastructure rows and one summary row for followed devices.
 * Meross (VAO-50) and HA devices (VAO-52) are folded into that row; network devices (VAO-51)
 * belong to their own card and are excluded here.
 */
fun homeDevicesSection(statuses: StatusResponse?): HomeDevicesSection {
    val comps = statuses?.components ?: infrastructurePlaceholders()
    val infrastructure = INFRASTRUCTURE_COMPONENT_IDS.mapNotNull { id -> comps.firstOrNull { it.id == id } }
    val followed = comps.filter { it.id.startsWith("ha:") || it.id.startsWith("meross:") }.sortedBy { it.id }
    return HomeDevicesSection(
        infrastructure = infrastructure,
        followed = followed,
        online = followed.count { it.ok },
        offline = followed.count { !it.ok },
    )
}

fun homeDevicesSummary(online: Int, offline: Int, format: String): String = String.format(format, online, offline)

/** Shown grey with "Inconnu" when the agent is unreachable and nothing is cached. */
fun infrastructurePlaceholders(): List<ComponentStatus> =
    INFRASTRUCTURE_COMPONENT_IDS.map { ComponentStatus(it, it, false, null, emptyMap(), "") }
