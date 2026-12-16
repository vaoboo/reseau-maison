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
        // Toutes, Indisponibles, Disponibles, séparateur, puis les puces de type
        assertEquals(5, typeChipIndex("light", chips))
    }

    @Test fun unknownTypeScrollsNowhere() {
        assertNull(typeChipIndex("switch", chips))
    }

    @Test fun noTypeChipsScrollsNowhere() {
        assertNull(typeChipIndex("cover", emptyList()))
    }
}
