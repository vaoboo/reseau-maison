package fr.maison.reseau

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-124 : refus de POST_NOTIFICATIONS => interrupteur général éteint + explication. */
class NotificationPermissionTest {

    @Test fun refusedPermission_turnsMasterOffAndExplains() {
        val d = masterSwitchDecision(wanted = true, permissionGranted = false, permissionRequired = true)
        assertFalse(d.master)
        assertTrue(d.showPermissionRefused)
    }

    @Test fun grantedPermission_turnsMasterOnNoExplanation() {
        val d = masterSwitchDecision(wanted = true, permissionGranted = true, permissionRequired = true)
        assertTrue(d.master)
        assertFalse(d.showPermissionRefused)
    }

    @Test fun permissionNotRequired_keepsPreviousBehaviour() {
        val d = masterSwitchDecision(wanted = true, permissionGranted = false, permissionRequired = false)
        assertTrue(d.master)
        assertFalse(d.showPermissionRefused)
    }

    @Test fun turningOff_neverExplains() {
        val d = masterSwitchDecision(wanted = false, permissionGranted = false, permissionRequired = true)
        assertFalse(d.master)
        assertFalse(d.showPermissionRefused)
    }

    @Test fun resumeWithDeniedPermission_forcesMasterOff() {
        assertFalse(effectiveMasterOnResume(savedMaster = true, permissionGranted = false, permissionRequired = true))
        assertTrue(effectiveMasterOnResume(savedMaster = true, permissionGranted = true, permissionRequired = true))
        assertTrue(effectiveMasterOnResume(savedMaster = true, permissionGranted = false, permissionRequired = false))
        assertFalse(effectiveMasterOnResume(savedMaster = false, permissionGranted = true, permissionRequired = true))
    }

    @Test fun refusedExplanationStringInStringsXml() {
        val candidates = listOf(
            "src/main/res/values/strings.xml",
            "app/src/main/res/values/strings.xml",
        )
        val file = candidates.map(::File).firstOrNull { it.exists() }
        assertNotNull("strings.xml introuvable depuis ${File("").absolutePath}", file)
        val xml = file!!.readText()
        val value = Regex("""<string name="notif_permission_refused">([^<]+)</string>""").find(xml)?.groupValues?.get(1)
        assertNotNull("chaîne notif_permission_refused absente", value)
        assertTrue(value!!.contains("Réglages"))
        assertEquals(true, value.isNotBlank())
    }
}
