package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse

enum class DeviceKind { HomeAssistant, Meross }

data class DeviceRowUi(val component: ComponentStatus, val displayName: String)

data class DeviceGroupUi(val kind: DeviceKind, val rows: List<DeviceRowUi>)

/**
 * Grouped list behind the "Appareils suivis" row. Infrastructure rows and network inventory are never
 * part of it. Sorting is stable: by display name inside each group.
 */
fun followedDeviceGroups(statuses: StatusResponse?, unavailableOnly: Boolean = false): List<DeviceGroupUi> {
    val comps = statuses?.components.orEmpty().filter { it.ok.not() || !unavailableOnly }
    fun group(kind: DeviceKind, prefix: String): DeviceGroupUi? {
        val rows = comps.filter { it.id.startsWith(prefix) }
            .map { DeviceRowUi(it, it.label.ifBlank { it.id.removePrefix(prefix) }) }
            .sortedBy { it.displayName }
        return if (rows.isEmpty()) null else DeviceGroupUi(kind, rows)
    }
    return listOfNotNull(
        group(DeviceKind.HomeAssistant, "ha:"),
        group(DeviceKind.Meross, "meross:"),
    )
}
