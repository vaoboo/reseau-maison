package fr.maison.reseau

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowedModelTest {
    @Test
    fun toggled_adds_then_removes() {
        assertEquals(setOf("light.a"), toggled(emptySet(), "light.a"))
        assertEquals(emptySet<String>(), toggled(setOf("light.a"), "light.a"))
    }

    @Test
    fun is_followed_reads_the_set_and_false_when_not_loaded() {
        assertFalse(isFollowed(FollowedUi(null), "light.a"))
        assertTrue(isFollowed(FollowedUi(setOf("light.a")), "light.a"))
    }
}
