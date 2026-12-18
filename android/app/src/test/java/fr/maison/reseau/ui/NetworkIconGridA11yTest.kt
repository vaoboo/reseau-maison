package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VAO-109 : la grille d'icônes de « Modifier l'appareil » annonce chaque choix à TalkBack
 * (libellé distinct) et expose l'état sélectionné, sans dépendance Android.
 */
class NetworkIconGridA11yTest {
    @Test fun every_choice_has_a_distinct_non_empty_label() {
        val cells = iconChoiceCells("router")
        assertEquals(NETWORK_ICONS.size, cells.size)
        assertEquals(16, cells.size)
        val labels = cells.map { it.label }
        assertEquals(labels.size, labels.toSet().size)
        for (label in labels) assertNotEquals(0, label)
    }

    @Test fun selection_is_computed_for_each_choice() {
        for (choice in NETWORK_ICONS) {
            val selected = iconChoiceCells(choice.key).filter { it.selected }
            assertEquals(listOf(choice.key), selected.map { it.key })
        }
    }

    @Test fun unknown_or_null_selection_marks_nothing() {
        assertTrue(iconChoiceCells(null).none { it.selected })
        assertTrue(iconChoiceCells("salle_jeux").none { it.selected })
        assertTrue(iconChoiceCells("router").first().selected)
    }

    @Test fun cells_follow_the_catalog_order() {
        assertEquals(NETWORK_ICONS.map { it.key }, iconChoiceCells("tv").map { it.key })
        assertEquals(NETWORK_ICONS.map { it.label }, iconChoiceCells("tv").map { it.label })
    }
}
