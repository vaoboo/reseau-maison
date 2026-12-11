package fr.maison.reseau.ui

import fr.maison.reseau.ComponentStatus
import fr.maison.reseau.StatusResponse
import fr.maison.reseau.isStale
import fr.maison.reseau.newestCheckedAt
import fr.maison.reseau.parseInstantOrNull
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class HomeBannerModel(val level: StatusLevel, val title: String, val detail: String)

private val PARIS: ZoneId = ZoneId.of("Europe/Paris")
private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Global banner (spec "Écran Accueil"). Agent unreachable wins whatever the VPN state (B7);
 * data whose newest check is older than 5 min is "Unknown" (B6). [statuses] is the last known /status.
 */
fun homeBanner(
    statuses: StatusResponse?,
    vpn: Boolean,
    agentReachable: Boolean,
    now: Instant,
    lastResponseAt: Instant? = null,
): HomeBannerModel {
    if (!agentReachable) {
        val cause = if (vpn) "Le PC ou l'agent est peut-être arrêté" else "Le VPN est coupé ou l'agent est arrêté"
        val detail = lastResponseAt?.let { "$cause · dernière réponse à ${it.atZone(PARIS).format(HHMM)}" } ?: cause
        return HomeBannerModel(StatusLevel.Error, "Impossible de joindre l'agent", detail)
    }
    val comps = statuses?.components.orEmpty()
    val newest = newestCheckedAt(comps)
    if (statuses == null || comps.isEmpty() || newest == null || isStale(newest, now)) {
        val detail = newest?.let {
            val age = formatDuration(Duration.between(it, now).seconds.coerceAtLeast(0))
            "Dernier contrôle à ${it.atZone(PARIS).format(HHMM)} (il y a $age)"
        } ?: "Dernier contrôle trop ancien"
        return HomeBannerModel(StatusLevel.Unknown, "Données périmées", detail)
    }
    val at = (parseInstantOrNull(statuses.generatedAt) ?: newest).atZone(PARIS).format(HHMM)
    val n = comps.size
    val detail = "$n composant${if (n > 1) "s" else ""} · mis à jour à $at"
    val down = comps.filter { !it.ok }
    return when (down.size) {
        0 -> HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail)
        1 -> HomeBannerModel(StatusLevel.Error, singleDownTitle(down[0]), detail)
        // Names joined with no-break spaces inside each name, so a line only breaks between two names.
        else -> HomeBannerModel(
            StatusLevel.Error,
            "${down.size} composants indisponibles",
            down.joinToString(", ") { componentName(it).replace(' ', '\u00A0') } + " · mis à jour à $at",
        )
    }
}

/** French name of a component, as in the Components card. */
fun componentName(c: ComponentStatus): String = when (c.id) {
    "freebox" -> "Freebox"
    "home_assistant" -> "Home Assistant"
    "tapo" -> "Appareils Tapo"
    "agent" -> "Agent sur le PC"
    else -> c.label.ifBlank { c.id }
}

private fun singleDownTitle(c: ComponentStatus): String {
    val online = c.metrics["online"]?.toInt()
    val total = c.metrics["total"]?.toInt()
    return if (c.id == "tapo" && online != null && total != null && total > online) {
        "Appareils Tapo : ${total - online} hors ligne"
    } else "${componentName(c)} indisponible"
}

/** Tapo row pill: "En ligne" when all answer, "1 hors ligne" when some do, "Hors ligne" when none. */
fun tapoChipText(online: Int, total: Int): String = when {
    online >= total -> "En ligne"
    online <= 0 -> "Hors ligne"
    else -> "${total - online} hors ligne"
}

/**
 * Tapo panel: [offline] device names (from /entities when known, else the entity id), the line about the
 * others, and [detailKnown] false when the agent did not send the list (older agent, Home Assistant down).
 */
data class TapoSheetModel(val offline: List<String>, val othersLine: String, val detailKnown: Boolean)

fun tapoSheet(offline: List<String>, online: Int, total: Int, names: Map<String, String>): TapoSheetModel {
    val known = offline.size == (total - online).coerceAtLeast(0)
    val others = if (offline.isEmpty()) "$online en ligne" else "$online autre${if (online > 1) "s" else ""} en ligne"
    return TapoSheetModel(if (known) offline.map { names[it] ?: it } else emptyList(), others, known)
}
