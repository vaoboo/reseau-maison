package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStats

data class StatsGroups(val infrastructure: List<ComponentStats>, val devices: List<ComponentStats>)

/** Statistics: the four infrastructure strips first, followed by the collapsed "Appareils" group. */
fun groupStatsComponents(components: List<ComponentStats>): StatsGroups {
    val infrastructure = INFRASTRUCTURE_COMPONENT_IDS.mapNotNull { id -> components.firstOrNull { it.id == id } }
    val devices = components.filter { it.id.startsWith("ha:") || it.id.startsWith("meross:") }.sortedBy { it.id }
    return StatsGroups(infrastructure, devices)
}

/** Mean of the measured components only, rounded to the nearest percent. */
fun devicesGroupPct(devices: List<ComponentStats>): Int? {
    val measured = devices.mapNotNull { it.availabilityPct }
    return if (measured.isEmpty()) null else (measured.sum() / measured.size).toInt()
}

fun devicesGroupLabel(count: Int, pct: Int?, format: String): String =
    String.format(format, count, pct ?: 0)

/**
 * VAO-76 : le groupe « Appareils » ne garde que les appareils de la sélection de suivi
 * de CET appareil (`ha:<device_id>` d'une entité suivie, `meross:<entité principale>` suivie).
 */
fun filterStatsDevices(devices: List<ComponentStats>, followedDeviceIds: Set<String>): List<ComponentStats> =
    devices.filter { it.id in followedDeviceIds }
