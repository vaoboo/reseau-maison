package fr.maison.reseau

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** VAO-60 : l'application s'affiche sous le nom « VaoHome_IA » (lanceur et écran Accueil). */
class AppNameStringsTest {
    private fun stringsXml(): String {
        val candidates = listOf(
            "src/main/res/values/strings.xml",
            "app/src/main/res/values/strings.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.exists() }
        assertNotNull("strings.xml introuvable depuis ${File("").absolutePath}", file)
        return file!!.readText()
    }

    private fun stringValue(xml: String, name: String): String? =
        Regex("""<string name="$name">([^<]+)</string>""").find(xml)?.groupValues?.get(1)

    @Test
    fun appNameIsVaoHomeIA() {
        assertEquals("VaoHome_IA", stringValue(stringsXml(), "app_name"))
    }

    @Test
    fun homeTitleIsVaoHomeIA() {
        assertEquals("VaoHome_IA", stringValue(stringsXml(), "home_title"))
    }
}
