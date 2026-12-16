package fr.maison.reseau

import fr.maison.reseau.ui.UiStrings
import fr.maison.reseau.ui.homeBanner
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * VAO-56 (alignement demandé le 15/12/2026) : le composant agent s'appelle
 * « Agent (PC) » partout — Accueil, bannière et Statistiques (libellé fourni
 * par l'agent dans /stats/components) — et non plus « Agent sur le PC ».
 */
class AgentLabelTest {
    private fun stringsXml(): String {
        val candidates = listOf(
            "src/main/res/values/strings.xml",
            "app/src/main/res/values/strings.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.exists() }
        assertNotNull("strings.xml introuvable depuis ${File("").absolutePath}", file)
        return file!!.readText()
    }

    @Test
    fun componentAgentStringIsAgentPC() {
        val xml = stringsXml()
        val value = Regex("""<string name="component_agent">([^<]+)</string>""").find(xml)?.groupValues?.get(1)
        assertEquals("Agent (PC)", value)
    }

    @Test
    fun uiStringsDefaultIsAgentPC() {
        assertEquals("Agent (PC)", UiStrings().componentAgent)
    }

    @Test
    fun bannerNamesTheAgentAsAgentPC() {
        fun c(id: String, ok: Boolean = true) =
            ComponentStatus(id, id, ok, null, emptyMap(), "2026-12-11T09:59:00+00:00")
        val s = StatusResponse(
            "2026-12-11T09:59:00+00:00",
            listOf(c("freebox"), c("home_assistant"), c("tapo"), c("agent", ok = false)),
        )
        val banner = homeBanner(s, vpn = true, agentReachable = true, now = Instant.parse("2026-12-11T10:00:00Z"))
        assertEquals("Agent (PC) indisponible", banner.title)
    }
}
