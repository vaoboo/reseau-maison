package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VAO-110 (UX-03) : à la police 1,3 une durée ou un débit affiché ne doit jamais être coupé
 * entre un nombre et son unité, ni après le « / » d'une unité (« 4 Mb/ » / « s »).
 * Le helper d'affichage lie les fragments sans changer les chaînes produites par Format.kt.
 */
class FormatNoBreakTest {
    private val nbsp = '\u00A0'
    private val wordJoiner = '\u2060'

    @Test
    fun duration_keeps_every_number_bonded_to_its_unit() {
        listOf(45L, 300L, 3_600L, 6_600L, 302_400L).forEach { seconds ->
            val text = bondUnits(formatDuration(seconds))
            assertFalse(
                "espace sécable entre un nombre et son unité dans « $text »",
                text.contains(Regex("\\d \\S")),
            )
            assertTrue("aucune espace insécable dans « $text »", text.contains(nbsp))
        }
        assertEquals("3\u00A0j\u00A012\u00A0h", bondUnits(formatDuration(302_400)))
    }

    @Test
    fun rates_keep_their_unit_whole_after_the_slash() {
        val rates = listOfNotNull(formatMbps(41.3), formatLineRate(1_000.0), formatLineRate(2_500.0))
        rates.forEach { text ->
            val bonded = bondUnits(text)
            val slash = bonded.indexOf('/')
            assertTrue("unité sans « / » dans « $bonded »", slash >= 0)
            assertEquals("césure possible après le « / » de « $bonded »", wordJoiner, bonded[slash + 1])
        }
    }

    @Test
    fun ordinary_prose_is_left_alone() {
        assertEquals("Indisponible depuis", bondUnits("Indisponible depuis"))
        assertEquals("2 appareils connectés", bondUnits("2 appareils connectés"))
    }
}
