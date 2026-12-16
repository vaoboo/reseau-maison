package fr.maison.reseau.ui

import fr.maison.reseau.EntityStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VAO-65 (revue G5) : ligne « À surveiller » de Statistiques.
 * Un identifiant technique d'un seul mot (pas de nom d'affichage) tient sur
 * UNE ligne avec points de suspension au milieu (R1, comme l'identifiant
 * d'homonyme dans Entités, VAO-8) : jamais coupé en pleine chaîne sur deux
 * lignes. Un nom en plusieurs mots garde ses deux lignes au plus (césure aux
 * espaces). La note de coupures est liée par des espaces insécables dans
 * « la plus » puis dans « longue : … » (durée comprise) : à police 1,0 la
 * ligne casse avant « la plus longue », à police 1,3 entre « plus » et
 * « longue » si la place manque, mais la durée ne peut jamais rester seule
 * ni être tronquée (R2, « note entière prioritaire »). Le nom complet reste
 * visible dans le Détail.
 */
class WatchRowModelTest {
    private fun entity(
        id: String = "device_tracker.very_long_technical_identifier_without_spaces_1234567890",
        friendly: String? = null,
        outages: Int = 6,
        longest: Long = 7200,
    ) = EntityStats(id, friendlyName = friendly, outageCount = outages, longestOutageS = longest)

    @Test
    fun longTechnicalIdWithoutFriendlyName_oneLineMiddleEllipsis() {
        val row = watchRowModel(entity())
        assertEquals("device_tracker.very_long_technical_identifier_without_spaces_1234567890", row.title)
        assertEquals(1, row.titleMaxLines)
        assertTrue(row.titleMiddleEllipsis)
    }

    @Test
    fun shortTechnicalId_textUnchangedOneLine() {
        // Court : il tient sur la ligne, aucun point de suspension ne s'affiche.
        val row = watchRowModel(entity(id = "switch.a", outages = 1, longest = 4800))
        assertEquals("switch.a", row.title)
        assertEquals(1, row.titleMaxLines)
        assertTrue(row.titleMiddleEllipsis)
        assertEquals("1\u00A0coupure · 1\u00A0h\u00A020", row.subtitle)
    }

    @Test
    fun friendlyNameInSeveralWords_twoLinesAtSpacesOnly() {
        val row = watchRowModel(entity(friendly = "Lampe du salon principal", outages = 2, longest = 6600))
        assertEquals("Lampe du salon principal", row.title)
        assertEquals(2, row.titleMaxLines)
        assertFalse(row.titleMiddleEllipsis)
        assertEquals("2\u00A0coupures · la\u00A0plus longue\u00A0:\u00A01\u00A0h\u00A050", row.subtitle)
        assertEquals(2, row.subtitleMaxLines)
    }

    @Test
    fun friendlyNameInOneWord_oneLineMiddleEllipsisLikeIdentifiers() {
        val row = watchRowModel(entity(friendly = "Garage"))
        assertEquals("Garage", row.title)
        assertEquals(1, row.titleMaxLines)
        assertTrue(row.titleMiddleEllipsis)
    }

    @Test
    fun outageNote_longestSegmentBondedSoDurationIsNeverAlone() {
        // « la plus » est lié, et « longue : 3 j 12 h » aussi (durée comprise,
        // espaces insécables) : césure possible avant « la plus longue », ou
        // entre « plus » et « longue » à police 1,3, jamais entre « longue »,
        // « : » et la durée, ni dans la durée. Tout le segment lié ferait
        // tronquer la fin de la durée à police 1,3 sur S25 (vérifié sur
        // capture) : la note entière reste prioritaire sur la césure parfaite.
        val row = watchRowModel(entity(outages = 12, longest = 302400))
        assertEquals("12\u00A0coupures · la\u00A0plus longue\u00A0:\u00A03\u00A0j\u00A012\u00A0h", row.subtitle)
        assertEquals(2, row.subtitleMaxLines)
        assertFalse(row.subtitle.substringAfter("longue").contains(' '))
        assertTrue(row.subtitle.split(" · ")[1].startsWith("la\u00A0plus"))
    }

    @Test
    fun noOutage_noteKeptWhole() {
        val row = watchRowModel(entity(outages = 0, longest = 0))
        assertEquals("Aucune\u00A0coupure", row.subtitle)
    }
}
