package fr.maison.reseau.ui

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class EntityRowInksTest {
    @Test
    fun pctInkFollowsTheThresholds() {
        assertEquals(Ink.OnSurface, pctInk(99.8))
        assertEquals(Ink.Warning, pctInk(97.0))
        assertEquals(Ink.Error, pctInk(0.0))
        assertEquals(Ink.OnSurface, pctInk(null))
    }

    @Test
    fun unselectedRowsKeepTheV33Colors() {
        assertEquals(EntityRowInks(Ink.OnSurface, Ink.OnSurfaceVariant, Ink.OnSurface, Ink.OnSurfaceVariant, badgeRing = false),
            entityRowInks(selected = false, down = false, pct = 100.0))
        assertEquals(EntityRowInks(Ink.OnSurface, Ink.OnErrorContainer, Ink.Error, Ink.OnSurfaceVariant, badgeRing = false),
            entityRowInks(selected = false, down = true, pct = 0.0))
        assertEquals(Ink.Warning, entityRowInks(selected = false, down = false, pct = 97.0).pct)
    }

    @Test
    fun selectedRowsUseOnPrimaryContainerAndARingedBadge() {
        val all = EntityRowInks(Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, Ink.OnPrimaryContainer, badgeRing = true)
        assertEquals(all, entityRowInks(selected = true, down = true, pct = 0.0))
        assertEquals(all, entityRowInks(selected = true, down = false, pct = 97.0))
        assertEquals(all, entityRowInks(selected = true, down = false, pct = null))
        assertFalse(entityRowInks(selected = false, down = true, pct = 0.0).badgeRing)
    }

    @Test
    fun inksMapToThemeTokens() {
        for (c in listOf(LightColors, DarkColors)) {
            assertEquals(c.onSurface, Ink.OnSurface.color(c))
            assertEquals(c.onSurfaceVariant, Ink.OnSurfaceVariant.color(c))
            assertEquals(c.onPrimaryContainer, Ink.OnPrimaryContainer.color(c))
            assertEquals(c.onErrorContainer, Ink.OnErrorContainer.color(c))
            assertEquals(c.warning, Ink.Warning.color(c))
            assertEquals(c.error, Ink.Error.color(c))
        }
    }

    @Test
    fun selectedRowTextContrastIsAtLeast45() {
        for (c in listOf(LightColors, DarkColors)) {
            val ratio = contrast(Ink.OnPrimaryContainer.color(c), c.primaryContainer)
            assertTrue("contraste $ratio", ratio >= 4.5)
        }
    }

    private fun luminance(c: Color): Double {
        fun ch(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }
}
