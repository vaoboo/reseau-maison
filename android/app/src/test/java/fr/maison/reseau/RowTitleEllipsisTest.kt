package fr.maison.reseau

import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VAO-29 (R1) : la ligne d'une entité sans nom coupe l'identifiant au milieu ; un nom reste coupé à la fin. */
class RowTitleEllipsisTest {
    private fun e(id: String, name: String?) =
        Entity(id, id.substringBefore('.'), "off", name, null, "2026-12-11T06:23:00+00:00", JsonObject(emptyMap()))

    @Test
    fun anUnnamedEntityCutsItsIdentifierInTheMiddle() {
        assertTrue(cutTitleInTheMiddle(e("device_tracker.dp_2_1_tracker_salon", null)))
    }

    @Test
    fun aNamedEntityKeepsTheEndEllipsis() {
        assertFalse(cutTitleInTheMiddle(e("sensor.x", "(msg100) - Do Not Disturb")))
    }
}
