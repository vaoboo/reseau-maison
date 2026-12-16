package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Test

class HtmlTextTest {
    @Test fun decodesTheCommonEntities() {
        assertEquals("50\" QLED Bureau", decodeHtmlEntities("50&quot; QLED Bureau"))
        assertEquals("Sonos & Cie <salon>", decodeHtmlEntities("Sonos &amp; Cie &lt;salon&gt;"))
        assertEquals("Lampe d'été", decodeHtmlEntities("Lampe d&#39;été"))
    }

    @Test fun decodesNumericForms() {
        assertEquals("A\"B", decodeHtmlEntities("A&#34;B"))
        assertEquals("A\"B", decodeHtmlEntities("A&#x22;B"))
    }

    @Test fun neverDecodesTwice() {
        assertEquals("&quot;", decodeHtmlEntities("&amp;quot;"))
    }

    @Test fun leavesPlainNamesAlone() {
        assertEquals("Salon", decodeHtmlEntities("Salon"))
        assertEquals("&inconnu;", decodeHtmlEntities("&inconnu;"))
    }
}
