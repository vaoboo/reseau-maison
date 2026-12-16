package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntityChipScrollTest {
    private val chips = listOf(TypeChip("cover", "Volets"), TypeChip("light", "Lumières"))

    @Test fun noCheckedTypeScrollsNowhere() {
        assertNull(typeChipIndex(null, chips))
    }

    @Test fun checkedTypeFollowsTheFixedChipsAndTheDivider() {
        // Toutes, Indisponibles, Disponibles, Avec coupures, séparateur, puis les puces de type
        // (6 attendu : exception TDD validée par l'utilisateur le 16/12/2026, puce « Avec coupures » de VAO-19)
        assertEquals(6, typeChipIndex("light", chips))
    }

    @Test fun unknownTypeScrollsNowhere() {
        assertNull(typeChipIndex("switch", chips))
    }

    @Test fun noTypeChipsScrollsNowhere() {
        assertNull(typeChipIndex("cover", emptyList()))
    }
}
