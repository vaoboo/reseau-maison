package fr.maison.reseau

import fr.maison.reseau.ui.HealthBand
import fr.maison.reseau.ui.HealthScore
import fr.maison.reseau.ui.HealthKind
import fr.maison.reseau.ui.HealthContribution
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetModelTest {
    private val ok = HealthScore(100, HealthBand.Bon, listOf(HealthContribution(HealthKind.Components,0,0)))
    private val degraded = HealthScore(62, HealthBand.Degrade, emptyList())

    @Test fun ok_noDown_summaryOnly() {
        val w = widgetText(health=ok, downNames=emptyList(), reachable=true, configured=true, timeLabel="14:02")
        assertEquals(WidgetKind.Ok, w.kind); assertEquals("Maison OK", w.title)
        assertEquals("100", w.scoreText); assertTrue(w.lines.isEmpty())
        val small = widgetText(health=ok, downNames=emptyList(), reachable=true, configured=true, timeLabel="14:02", compact=true)
        assertEquals(w.title, small.title); assertTrue(small.lines.isEmpty())
    }
    @Test fun down_namesMax3_plusOthers() {
        val w = widgetText(health=degraded, downNames=listOf("Caméra garage","Prise bureau","Lampe salon","Volet cuisine"), reachable=true, configured=true, timeLabel="14:02")
        assertEquals(WidgetKind.Down, w.kind)
        assertEquals("4 en coupure", w.title)
        assertEquals(listOf("Caméra garage","Prise bureau","Lampe salon"), w.lines)
        assertEquals("+1 autre", w.moreText)
        assertEquals("62", w.scoreText)
    }
    @Test fun compact_neverNames() {
        val w = widgetText(health=degraded, downNames=listOf("Caméra garage"), reachable=true, configured=true, timeLabel="14:02", compact=true)
        assertTrue(w.lines.isEmpty()); assertEquals("1 en coupure", w.title)
    }
    @Test fun unreachableOrNotConfigured_unknown_neverOk() {
        val a = widgetText(health=null, downNames=emptyList(), reachable=false, configured=true, timeLabel="14:02")
        assertEquals(WidgetKind.Unknown, a.kind); assertEquals("État inconnu", a.title); assertEquals("—", a.scoreText)
        val b = widgetText(health=null, downNames=emptyList(), reachable=true, configured=false, timeLabel="14:02")
        assertEquals(WidgetKind.Unknown, b.kind)
        val c = widgetText(health=null, downNames=emptyList(), reachable=true, configured=true, timeLabel="14:02")
        assertEquals(WidgetKind.Unknown, c.kind) // pas de score = pas de vert inventé
    }
    @Test fun timeLabelKept() {
        assertEquals("lu à 14:02", widgetText(ok, emptyList(), true, true, "14:02").timeText)
    }
}
