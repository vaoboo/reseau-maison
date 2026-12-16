package fr.maison.reseau.ui

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * VAO-66 (revue G1) : sous-titre complet de la rangée Scan de l'Accueil
 * (synthèse réseau + état agent VAO-55). La composition retient la forme courte
 * du ticket (« Agent : en ligne · il y a 18 s ») et lie chaque syntagme par des
 * espaces insécables (R1/R2) : le retour à la ligne ne peut couper ni
 * « Dernier succès » (absent de la forme courte), ni « il y a … », ni laisser
 * la durée seule en début de ligne suivante. Sans données agent (agent plus
 * ancien), la seule synthèse réseau s'affiche, comme avant.
 */
class ScanSubtitleModelTest {
    private val now: Instant = Instant.parse("2026-12-11T10:00:00Z")
    private val strings = UiStrings()
    private val network = "41 appareils connectés"
    private val networkBonded = "41\u00A0appareils\u00A0connectés"

    private fun agentText(status: String?, successAgoS: Long?): String? {
        if (status == null) return agentStatusText(null, null, null, now, strings)
        val success = successAgoS?.let { now.epochSecond - it }
        return agentStatusText(status, success, now.epochSecond - 2, now, strings)
    }

    @Test
    fun recentSuccessInSeconds_shortBondedForm() {
        assertEquals(
            "$networkBonded · Agent\u00A0: en\u00A0ligne · il\u00A0y\u00A0a\u00A018\u00A0s",
            scanRowSubtitle(network, agentText("ok", 18)),
        )
    }

    @Test
    fun recentSuccessInMinutes_shortBondedForm() {
        assertEquals(
            "$networkBonded · Agent\u00A0: en\u00A0ligne · il\u00A0y\u00A0a\u00A05\u00A0min",
            scanRowSubtitle(network, agentText("ok", 300)),
        )
    }

    @Test
    fun errorKeepsAgeOfLastSuccess() {
        assertEquals(
            "$networkBonded · Agent\u00A0: erreur · il\u00A0y\u00A0a\u00A01\u00A0h",
            scanRowSubtitle(network, agentText("error", 3600)),
        )
    }

    @Test
    fun offlineWithoutSuccess_hasNoAgeSegment() {
        assertEquals(
            "$networkBonded · Agent\u00A0: hors\u00A0ligne",
            scanRowSubtitle(network, agentText("offline", null)),
        )
    }

    @Test
    fun noAgentData_networkSummaryOnly() {
        assertEquals(networkBonded, scanRowSubtitle(network, null))
        assertEquals(networkBonded, scanRowSubtitle(network, agentText(null, null)))
    }

    @Test
    fun successOneHourFifty_durationStaysBoundToIlYaA() {
        assertEquals(
            "$networkBonded · Agent\u00A0: en\u00A0ligne · il\u00A0y\u00A0a\u00A01\u00A0h\u00A050",
            scanRowSubtitle(network, agentText("ok", 6600)),
        )
    }

    @Test
    fun successThreeDaysTwelveHours_durationStaysBoundToIlYaA() {
        assertEquals(
            "$networkBonded · Agent\u00A0: hors\u00A0ligne · il\u00A0y\u00A0a\u00A03\u00A0j\u00A012\u00A0h",
            scanRowSubtitle(network, agentText("offline", 302400)),
        )
    }

    @Test
    fun unknownNetwork_fallbackSummaryBondedWithAgent() {
        assertEquals(
            "Inventaire\u00A0non\u00A0disponible · Agent\u00A0: en\u00A0ligne · il\u00A0y\u00A0a\u00A045\u00A0s",
            scanRowSubtitle("Inventaire non disponible", agentText("ok", 45)),
        )
    }
}
