package fr.maison.reseau.ui

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * VAO-55 (V3.7) : texte d'état de l'agent affiché dans la rangée Scan de l'Accueil.
 * `agentStatusText` rend « en ligne · Dernier succès il y a 5 min » à partir des champs
 * optionnels de /status ; sans données (agent plus ancien), elle rend null et l'écran
 * garde la seule synthèse réseau.
 */
class AgentStatusModelTest {
    private val now: Instant = Instant.parse("2026-12-11T10:00:00Z")
    private val strings = UiStrings()

    private fun epoch(iso: String): Long = Instant.parse(iso).epochSecond

    @Test
    fun okWithLastSuccess() {
        assertEquals(
            "Agent : en ligne · Dernier succès il y a 5 min",
            agentStatusText("ok", epoch("2026-12-11T09:55:00Z"), epoch("2026-12-11T09:58:00Z"), now, strings),
        )
    }

    @Test
    fun errorKeepsLastSuccess() {
        assertEquals(
            "Agent : erreur · Dernier succès il y a 1 h",
            agentStatusText("error", epoch("2026-12-11T09:00:00Z"), epoch("2026-12-11T09:59:00Z"), now, strings),
        )
    }

    @Test
    fun offlineWithoutSuccessSaysNoSuccessYet() {
        assertEquals(
            "Agent : hors ligne",
            agentStatusText("offline", 0L, epoch("2026-12-11T09:59:00Z"), now, strings),
        )
    }

    @Test
    fun unknownStatusValueIsIgnored() {
        assertNull(agentStatusText("bogus", epoch("2026-12-11T09:55:00Z"), epoch("2026-12-11T09:58:00Z"), now, strings))
    }

    @Test
    fun missingDataReturnsNull() {
        assertNull(agentStatusText(null, null, null, now, strings))
        assertNull(agentStatusText("ok", null, null, now, strings))
    }

    @Test
    fun futureOrNowSuccessClampsToZero() {
        // last_success dans le futur (horloge décalée) : durée bornée à 0, jamais négative.
        assertEquals(
            "Agent : en ligne · Dernier succès il y a 0 s",
            agentStatusText("ok", epoch("2026-12-11T10:05:00Z"), epoch("2026-12-11T09:59:00Z"), now, strings),
        )
    }
}
