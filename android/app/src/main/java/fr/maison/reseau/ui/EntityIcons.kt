package fr.maison.reseau.ui

import fr.maison.reseau.OPENING_CLASSES

/** Row icon of an entity; drawn by [EntitiesScreen]. The thermometer is kept for temperature sensors only. */
enum class EntityIconKind { Bulb, Plug, Drop, Door, Thermo, Computer, Wifi, Home, Gear, Check, Button, Camera, Person, Bolt, Bell, Dot }

/** By Home Assistant domain, refined by device_class; anything not listed is a neutral dot. */
fun entityIconKind(domain: String, deviceClass: String?): EntityIconKind = when {
    domain == "light" -> EntityIconKind.Bulb
    domain == "switch" -> EntityIconKind.Plug
    deviceClass == "humidity" -> EntityIconKind.Drop
    deviceClass in OPENING_CLASSES -> EntityIconKind.Door
    domain == "sensor" && deviceClass == "temperature" -> EntityIconKind.Thermo
    domain == "sensor" && (deviceClass == "power" || deviceClass == "energy") -> EntityIconKind.Bolt
    domain == "update" -> EntityIconKind.Computer
    domain == "device_tracker" -> EntityIconKind.Wifi
    domain == "zone" -> EntityIconKind.Home
    domain == "person" -> EntityIconKind.Person
    domain == "automation" || domain == "script" || domain == "scene" -> EntityIconKind.Gear
    domain == "input_boolean" -> EntityIconKind.Check
    domain == "button" || domain == "input_button" -> EntityIconKind.Button
    domain == "camera" -> EntityIconKind.Camera
    domain == "event" -> EntityIconKind.Bell
    else -> EntityIconKind.Dot
}
