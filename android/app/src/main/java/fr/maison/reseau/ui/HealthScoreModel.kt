package fr.maison.reseau.ui

import fr.maison.reseau.StatusResponse
import fr.maison.reseau.isStale
import fr.maison.reseau.newestCheckedAt
import java.time.Instant

enum class HealthBand { Bon, Correct, Degrade, Critique }
enum class HealthKind { Components, Entities, Box30, Tapo }

data class HealthContribution(val kind: HealthKind, val count: Int?, val points: Int, val unknown: Boolean = false)

data class HealthScore(val score: Int, val band: HealthBand, val contributions: List<HealthContribution>)

fun healthBand(score: Int): HealthBand = when {
    score >= 90 -> HealthBand.Bon
    score >= 70 -> HealthBand.Correct
    score >= 40 -> HealthBand.Degrade
    else -> HealthBand.Critique
}

/** VAO-94 pondérations BA validées. null = facteur inconnu (0 pt, listé). */
fun computeHealthScore(downCountedComponents: Int, unavailableEntities: Int?, boxAvailability30: Double?, tapoOffline: Int?): HealthScore {
    val contribs = mutableListOf<HealthContribution>()
    contribs += HealthContribution(HealthKind.Components, downCountedComponents, -30 * downCountedComponents.coerceAtLeast(0))
    if (unavailableEntities == null) contribs += HealthContribution(HealthKind.Entities, null, 0, unknown = true)
    else contribs += HealthContribution(HealthKind.Entities, unavailableEntities, -2 * unavailableEntities.coerceAtLeast(0).coerceAtMost(10))
    if (boxAvailability30 == null) contribs += HealthContribution(HealthKind.Box30, null, 0, unknown = true)
    else {
        val pts = when { boxAvailability30 < 99.0 -> -10; boxAvailability30 < 99.9 -> -5; else -> 0 }
        contribs += HealthContribution(HealthKind.Box30, null, pts)
    }
    if (tapoOffline == null) contribs += HealthContribution(HealthKind.Tapo, null, 0, unknown = true)
    else contribs += HealthContribution(HealthKind.Tapo, tapoOffline, -tapoOffline.coerceAtLeast(0).coerceAtMost(10))
    val score = (100 + contribs.sumOf { it.points }).coerceIn(0, 100)
    return HealthScore(score, healthBand(score), contribs)
}

/** Null when no score must be shown: not configured, unreachable, stale or missing banner data (VAO-53 rules). */
fun healthScoreFromStatus(statuses: StatusResponse?, configured: Boolean, reachable: Boolean, now: Instant, unavailableEntities: Int?, boxAvailability30: Double?): HealthScore? {
    if (!configured || !reachable || statuses == null) return null
    val comps = bannerComponents(statuses)
    val newest = newestCheckedAt(comps) ?: return null
    if (comps.isEmpty() || isStale(newest, now)) return null
    val down = comps.count { !it.ok }
    val tapo = statuses.components.firstOrNull { it.id == "tapo" }
    val tapoOffline = tapo?.metrics?.let { m ->
        val online = m["online"]?.toInt(); val total = m["total"]?.toInt()
        if (online != null && total != null) (total - online).coerceAtLeast(0) else null
    }
    return computeHealthScore(down, unavailableEntities, boxAvailability30, tapoOffline)
}
