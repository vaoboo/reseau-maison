package fr.maison.reseau.ui

import fr.maison.reseau.RowDot
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * VAO-68 (revue G2) : la rangée « Appareils suivis » de l'Accueil.
 * Aucun appareil suivi (0 en ligne / 0 hors ligne) ne doit jamais afficher
 * la pastille verte « En ligne » : état neutre, comme l'écran de destination
 * (« Aucun appareil suivi »). Les cas N > 0 et agent injoignable sont inchangés.
 */
class FollowedRowModelTest {
    // Même forme que la ressource home_devices_summary après VAO-68 :
    // espaces insécables dans les syntagmes comptés (R1/R2, pas de « ligne » orphelin).
    private val summaryFormat = "%1\$d\u00A0en\u00A0ligne · %2\$d\u00A0hors\u00A0ligne"
    private val emptyText = "Aucun appareil suivi"

    @Test
    fun zeroFollowed_reachable_dotIsGreyNotGreen() {
        assertEquals(RowDot.Grey, followedRowDot(reachable = true, total = 0, offline = 0))
    }

    @Test
    fun zeroFollowed_reachable_subtitleIsEmptyTextNotCounts() {
        assertEquals(
            emptyText,
            followedRowSubtitle(
                reachable = true, total = 0, online = 0, offline = 0,
                summaryFormat = summaryFormat, emptyText = emptyText,
            ),
        )
    }

    @Test
    fun allOnline_withDevices_dotIsGreen() {
        assertEquals(RowDot.Green, followedRowDot(reachable = true, total = 3, offline = 0))
    }

    @Test
    fun allOnline_withDevices_subtitleCountsOnlineAndOffline() {
        assertEquals(
            "3\u00A0en\u00A0ligne · 0\u00A0hors\u00A0ligne",
            followedRowSubtitle(
                reachable = true, total = 3, online = 3, offline = 0,
                summaryFormat = summaryFormat, emptyText = emptyText,
            ),
        )
    }

    @Test
    fun someOffline_dotIsRed() {
        assertEquals(RowDot.Red, followedRowDot(reachable = true, total = 3, offline = 2))
    }

    @Test
    fun someOffline_subtitleCountsOnlineAndOffline() {
        assertEquals(
            "1\u00A0en\u00A0ligne · 2\u00A0hors\u00A0ligne",
            followedRowSubtitle(
                reachable = true, total = 3, online = 1, offline = 2,
                summaryFormat = summaryFormat, emptyText = emptyText,
            ),
        )
    }

    @Test
    fun unreachable_dotIsGreyEvenWithDevices() {
        assertEquals(RowDot.Grey, followedRowDot(reachable = false, total = 3, offline = 0))
        assertEquals(RowDot.Grey, followedRowDot(reachable = false, total = 3, offline = 2))
    }

    @Test
    fun unreachable_subtitleKeepsCountsNotEmptyText() {
        // Agent injoignable : comportement existant inchangé (« Inconnu » + décompte en cache).
        assertEquals(
            "1\u00A0en\u00A0ligne · 2\u00A0hors\u00A0ligne",
            followedRowSubtitle(
                reachable = false, total = 3, online = 1, offline = 2,
                summaryFormat = summaryFormat, emptyText = emptyText,
            ),
        )
        assertEquals(
            "0\u00A0en\u00A0ligne · 0\u00A0hors\u00A0ligne",
            followedRowSubtitle(
                reachable = false, total = 0, online = 0, offline = 0,
                summaryFormat = summaryFormat, emptyText = emptyText,
            ),
        )
    }
}
