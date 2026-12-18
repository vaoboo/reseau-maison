package fr.maison.reseau

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-123 : le lanceur doit proposer 2 widgets distincts (2×1 et 4×2) et
 *  le bouton Actualiser doit viser un receiver enregistré. */
class WidgetProvidersTest {
    private fun manifest(): String {
        val candidates = listOf(
            "src/main/AndroidManifest.xml",
            "app/src/main/AndroidManifest.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.exists() }
        assertNotNull("AndroidManifest.xml introuvable depuis ${File("").absolutePath}", file)
        return file!!.readText()
    }

    private fun receiverBlock(xml: String, className: String): String {
        val block = Regex("""<receiver[^>]*android:name="\.?$className"[^>]*>(.*?)</receiver>""", RegexOption.DOT_MATCHES_ALL)
            .find(xml)?.groupValues?.get(1)
        assertNotNull("receiver .$className sans bloc dans le manifest", block)
        return block!!
    }

    private fun receiverTag(xml: String, className: String): String =
        Regex("""<receiver[^>]*android:name="\.?$className"[^>]*>""").find(xml)?.value
            ?: error("receiver .$className introuvable")

    @Test fun bothSizesDeclaredWithAppwidgetUpdate() {
        val xml = manifest()
        val small = receiverBlock(xml, "CaiaWidget2x1")
        val large = receiverBlock(xml, "CaiaWidget4x2")
        assertTrue("2x1 sans APPWIDGET_UPDATE : invisible dans le sélecteur", small.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(large.contains("android.appwidget.action.APPWIDGET_UPDATE"))
        assertTrue(small.contains("@xml/widget_2x1_info"))
        assertTrue(large.contains("@xml/widget_4x2_info"))
        // Labels distincts pour que le sélecteur les distingue.
        assertFalse(receiverTag(xml, "CaiaWidget2x1") == receiverTag(xml, "CaiaWidget4x2"))
        assertTrue(receiverTag(xml, "CaiaWidget2x1").contains("widget_label_2x1"))
        assertTrue(receiverTag(xml, "CaiaWidget4x2").contains("widget_label_4x2"))
    }

    @Test fun refreshTargetsAreRegisteredSubclassesNotBase() {
        val targets = widgetRefreshTargetClassNames()
        assertTrue(targets.contains("fr.maison.reseau.CaiaWidget2x1"))
        assertTrue(targets.contains("fr.maison.reseau.CaiaWidget4x2"))
        assertFalse("la classe de base n'est pas déclarée dans le manifest", targets.contains("fr.maison.reseau.CaiaWidgetProvider"))
    }

    @Test fun compactDecidedByProviderWidth() {
        assertTrue(isCompactWidget(180))
        assertFalse(isCompactWidget(288))
    }
}
