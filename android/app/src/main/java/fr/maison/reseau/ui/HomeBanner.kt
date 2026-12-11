package fr.maison.reseau.ui

import fr.maison.reseau.StatusResponse
import fr.maison.reseau.isStale
import fr.maison.reseau.newestCheckedAt
import fr.maison.reseau.parseInstantOrNull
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
fun homeBanner(statuses: StatusResponse?, vpn: Boolean, agentReachable: Boolean, now: Instant): HomeBannerModel {
    if (!agentReachable) {
        val detail = if (vpn) "Le PC ou l'agent est peut-être arrêté" else "Le VPN est coupé ou l'agent est arrêté"
        return HomeBannerModel(StatusLevel.Error, "Impossible de joindre l'agent", detail)
    }
    val comps = statuses?.components.orEmpty()
    val newest = newestCheckedAt(comps)
    if (statuses == null || comps.isEmpty() || newest == null || isStale(newest, now)) {
        return HomeBannerModel(StatusLevel.Unknown, "Données périmées", "Dernier contrôle trop ancien")
    }
    val at = (parseInstantOrNull(statuses.generatedAt) ?: newest).atZone(PARIS).format(HHMM)
    val n = comps.size
    val detail = "$n composant${if (n > 1) "s" else ""} · mis à jour à $at"
    val down = comps.count { !it.ok }
    return when (down) {
        0 -> HomeBannerModel(StatusLevel.Ok, "Tout est en ligne", detail)
        1 -> HomeBannerModel(StatusLevel.Error, "1 composant indisponible", detail)
        else -> HomeBannerModel(StatusLevel.Error, "$down composants indisponibles", detail)
    }
}
