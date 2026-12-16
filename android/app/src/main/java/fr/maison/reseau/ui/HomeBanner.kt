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

data class HomeBannerModel(
    val level: StatusLevel,
    val title: String,
    val detail: String,
    val settingsButton: Boolean = false,
)

private val PARIS: ZoneId = ZoneId.of("Europe/Paris")
private val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Ids of the components counted by the global banner (VAO-53): Freebox, Home Assistant and Agent on the PC. */
internal val BANNER_COMPONENT_IDS = setOf("freebox", "home_assistant", "agent")

/** Only the counted components (see [BANNER_COMPONENT_IDS]) are returned; Tapo, Meross, ha: and net: are out of the global banner. */
fun bannerComponents(statuses: StatusResponse?): List<ComponentStatus> {
    val comps = statuses?.components.orEmpty()
    return comps.filter { it.id in BANNER_COMPONENT_IDS }
}

/**
 * Global banner (home screen). Not-configured (empty address) comes first: neutral, no network call.
 * Agent unreachable wins whatever the VPN state (B7); data whose newest check is older than 5 min is unknown.
 * Only the counted components (see [BANNER_COMPONENT_IDS]) are counted: Tapo, Meross, ha: and net: never
 * degrade the banner nor inflate its count (VAO-53).
 * [statuses] is the last known /status. [configured] is false when the agent address is empty.
 */
fun homeBanner(
    statuses: StatusResponse?,
    vpn: Boolean,
    agentReachable: Boolean,
    now: Instant,
    lastResponseAt: Instant? = null,
    configured: Boolean = true,
    strings: UiStrings = UiStrings(),
): HomeBannerModel {
    if (!configured) {
        return HomeBannerModel(StatusLevel.Unknown, strings.notConfigured, strings.notConfiguredDetail, settingsButton = true)
    }
    if (!agentReachable) {
        val cause = if (vpn) strings.unreachablePc else strings.unreachableVpn
        val detail = lastResponseAt?.let {
            cause + " \u00b7 " + String.format(strings.unreachableLast, it.atZone(PARIS).format(HHMM))
        } ?: cause
        return HomeBannerModel(StatusLevel.Error, strings.unreachable, detail, settingsButton = true)
    }
    val comps = bannerComponents(statuses)
    val newest = newestCheckedAt(comps)
    if (statuses == null || comps.isEmpty() || newest == null || isStale(newest, now)) {
        val detail = newest?.let {
            val age = formatDuration(Duration.between(it, now).seconds.coerceAtLeast(0))
            String.format(strings.staleDetail, it.atZone(PARIS).format(HHMM), age)
        } ?: strings.staleUnknown
        return HomeBannerModel(StatusLevel.Unknown, strings.stale, detail)
    }
    val at = (parseInstantOrNull(statuses.generatedAt) ?: newest).atZone(PARIS).format(HHMM)
    val n = comps.size
    val detail = String.format(if (n > 1) strings.componentsMany else strings.componentsOne, n, at)
    val down = comps.filter { !it.ok }
    return when (down.size) {
        0 -> HomeBannerModel(StatusLevel.Ok, strings.allOnline, detail)
        1 -> HomeBannerModel(StatusLevel.Error, singleDownTitle(down[0], strings), detail)
        // Names joined with no-break spaces inside each name, so a line only breaks between two names.
        else -> {
            val suffix = String.format(strings.componentsOne, n, at).substringAfter(" \u00b7 ")
            HomeBannerModel(
                StatusLevel.Error,
                String.format(strings.downMany, down.size),
                down.joinToString(", ") { componentName(it, strings).replace(' ', '\u00A0') } + " \u00b7 " + suffix,
            )
        }
    }
}

/** French name of a component, as in the Components card. */
fun componentName(c: ComponentStatus, strings: UiStrings = UiStrings()): String = when (c.id) {
    "freebox" -> strings.componentFreebox
    "home_assistant" -> strings.componentHomeAssistant
    "tapo" -> strings.componentTapo
    "agent" -> strings.componentAgent
    else -> c.label.ifBlank { c.id }
}

private fun singleDownTitle(c: ComponentStatus, strings: UiStrings = UiStrings()): String =
    String.format(strings.downOne, componentName(c, strings))

/** Tapo row pill text from strings (all online / some offline / none). */
fun tapoChipText(online: Int, total: Int, strings: UiStrings = UiStrings()): String = when {
    online >= total -> strings.chipOnline
    online <= 0 -> strings.chipOffline
    else -> String.format(strings.tapoDown, total - online).substringAfter(": ")
}

/**
 * Tapo panel: [offline] device names (from /entities when known, else the entity id), the line about the
 * others, and [detailKnown] false when the agent did not send the list (older agent, Home Assistant down).
 */
data class TapoSheetModel(val offline: List<String>, val othersLine: String, val detailKnown: Boolean)

fun tapoSheet(offline: List<String>, online: Int, total: Int, names: Map<String, String>, strings: UiStrings = UiStrings()): TapoSheetModel {
    val known = offline.size == (total - online).coerceAtLeast(0)
    val others = if (offline.isEmpty()) {
        String.format(strings.tapoAllOnline, online)
    } else if (online > 1) {
        String.format(strings.tapoOthersMany, online)
    } else {
        String.format(strings.tapoOthersOne, online)
    }
    return TapoSheetModel(if (known) offline.map { names[it] ?: it } else emptyList(), others, known)
}
