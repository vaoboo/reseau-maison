package fr.maison.reseau.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class EntityIconsTest {
    private fun k(domain: String, dc: String? = null) = entityIconKind(domain, dc)

    @Test fun lights_switches_and_classes() {
        assertEquals(EntityIconKind.Bulb, k("light"))
        assertEquals(EntityIconKind.Plug, k("switch"))
        assertEquals(EntityIconKind.Drop, k("sensor", "humidity"))
        listOf("door", "window", "garage_door", "opening").forEach { assertEquals(EntityIconKind.Door, k("binary_sensor", it)) }
        assertEquals(EntityIconKind.Thermo, k("sensor", "temperature"))
        assertEquals(EntityIconKind.Bolt, k("sensor", "power"))
        assertEquals(EntityIconKind.Bolt, k("sensor", "energy"))
    }

    @Test fun domains() {
        assertEquals(EntityIconKind.Computer, k("update"))
        assertEquals(EntityIconKind.Wifi, k("device_tracker"))
        assertEquals(EntityIconKind.Home, k("zone"))
        assertEquals(EntityIconKind.Person, k("person"))
        listOf("automation", "script", "scene").forEach { assertEquals(EntityIconKind.Gear, k(it)) }
        assertEquals(EntityIconKind.Check, k("input_boolean"))
        assertEquals(EntityIconKind.Button, k("button"))
        assertEquals(EntityIconKind.Button, k("input_button"))
        assertEquals(EntityIconKind.Camera, k("camera"))
        assertEquals(EntityIconKind.Bell, k("event"))
    }

    @Test fun everything_else_is_a_neutral_dot() {
        assertEquals(EntityIconKind.Dot, k("sensor"))
        assertEquals(EntityIconKind.Dot, k("sensor", "battery"))
        assertEquals(EntityIconKind.Dot, k("weather"))
        assertEquals(EntityIconKind.Dot, k("binary_sensor", "motion"))
    }
}
