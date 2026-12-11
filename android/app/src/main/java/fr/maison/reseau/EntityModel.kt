package fr.maison.reseau

import java.time.Duration
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import fr.maison.reseau.ui.formatSince
import java.util.Locale
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

fun displayName(e: Entity): String = e.friendlyName ?: e.entityId

fun displayState(e: Entity): String =
    if (e.unit.isNullOrBlank()) e.state else "${e.state} ${e.unit}"

val OPENING_CLASSES = setOf("door", "window", "garage_door", "opening")

fun deviceClass(e: Entity): String? = (e.attributes["device_class"] as? JsonPrimitive)?.contentOrNull

/** Grey icon badge: only a light or a switch that is off. */
fun isGreyOff(e: Entity): Boolean = (e.domain == "light" || e.domain == "switch") && e.state == "off"

/** Common Home Assistant states, in French; a state not listed is shown as sent. */
private val STATE_LABELS = mapOf(
    "home" to "À la maison",
    "not_home" to "Absent",
    "idle" to "Inactif",
    "playing" to "Lecture",
    "paused" to "En pause",
    "above_horizon" to "Levé",
    "below_horizon" to "Couché",
    "locked" to "Verrouillée",
    "unlocked" to "Déverrouillée",
)

/**
 * Row state line: lights and switches "Allumée · 80 %" / "Éteinte", doors "Ouverte" / "Fermée", other
 * detectors "Détecté" / "Rien", button presses "Appuyé hier 19:09", events "Dernier : 10/12 19:09", common
 * states translated, numbers with a decimal comma and a no-break space before the unit, `unknown` as
 * "Inconnu", anything else as sent by Home Assistant (an unparseable timestamp included).
 */
fun entityStateText(e: Entity, zone: ZoneId = ZoneId.of("Europe/Paris"), today: LocalDate = LocalDate.now(zone)): String {
    if (e.state == "unknown") return "Inconnu"
    if (e.domain == "binary_sensor" && deviceClass(e) in OPENING_CLASSES) {
        if (e.state == "on") return "Ouverte"
        if (e.state == "off") return "Fermée"
    }
    if (e.domain == "binary_sensor") {
        if (e.state == "on") return "Détecté"
        if (e.state == "off") return "Rien"
    }
    if (e.domain == "button" || e.domain == "input_button" || e.domain == "event") {
        if (parseInstantOrNull(e.state) != null) {
            val at = formatSince(e.state, zone, today)
            return if (e.domain == "event") "Dernier : $at" else "Appuyé $at"
        }
    }
    STATE_LABELS[e.state]?.let { return it }
    if ((e.domain == "light" || e.domain == "switch") && e.state == "off") return "Éteinte"
    if ((e.domain == "light" || e.domain == "switch") && e.state == "on") {
        val brightness = (e.attributes["brightness"] as? JsonPrimitive)?.doubleOrNull
        return if (e.domain == "light" && brightness != null) {
            "Allumée · ${Math.round(brightness * 100 / 255)}\u00A0%"
        } else "Allumée"
    }
    val number = e.state.toDoubleOrNull()?.let { e.state.replace('.', ',') }
    val value = number ?: e.state
    return if (e.unit.isNullOrBlank()) value else "$value\u00A0${e.unit}"
}

private fun sortKey(e: Entity): String = displayName(e).lowercase(Locale.ROOT)

/** Domains ascending; within a domain by display name (case-insensitive), then entityId. */
fun groupByDomain(entities: List<Entity>): Map<String, List<Entity>> =
    entities
        .groupBy { it.domain }
        .toSortedMap()
        .mapValues { (_, list) -> list.sortedWith(compareBy<Entity> { sortKey(it) }.thenBy { it.entityId }) }

private val COMBINING_MARKS = Regex("\\p{Mn}+")

/** Lower case without accents, for the search. */
private fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(COMBINING_MARKS, "").lowercase(Locale.ROOT)

/** entityId -> folded "name\nid", computed once per data set so typing does not re-fold every row. */
fun searchIndex(rows: List<EntityRow>): Map<String, String> =
    rows.associate { it.entity.entityId to fold((it.entity.friendlyName ?: "") + "\n" + it.entity.entityId) }

fun filterEntities(entities: List<Entity>, query: String): List<Entity> {
    val q = fold(query.trim())
    if (q.isEmpty()) return entities
    return entities.filter {
        fold(it.entityId).contains(q) || it.friendlyName?.let(::fold)?.contains(q) == true
    }
}

/** Strings shown raw, null as "null", objects/arrays as compact JSON. */
fun renderAttributeValue(v: JsonElement): String = when (v) {
    JsonNull -> "null"
    is JsonPrimitive -> if (v.isString) v.content else v.toString()
    else -> v.toString()
}

fun attributePairs(attributes: JsonObject): List<Pair<String, String>> =
    attributes.entries.sortedBy { it.key }.map { it.key to renderAttributeValue(it.value) }

/** French labels of common Home Assistant attribute keys (V3.2-22); other keys stay raw. */
private val ATTRIBUTE_LABELS = mapOf(
    "unit_of_measurement" to "Unité",
    "device_class" to "Classe d'appareil",
    "state_class" to "Type de mesure",
    "icon" to "Icône",
    "brightness" to "Luminosité",
    "color_mode" to "Mode de couleur",
    "battery_level" to "Batterie",
    "temperature" to "Température",
    "current_temperature" to "Température actuelle",
    "latitude" to "Latitude",
    "longitude" to "Longitude",
    "attribution" to "Source",
    "entity_picture" to "Image",
)

/** Attributes of the Detail: translated keys first (by label), then the raw ones under "Autres attributs". */
data class AttributeGroups(val known: List<Pair<String, String>>, val others: List<Pair<String, String>>)

/** V3.2-22 (G14): nothing is hidden but friendly_name, already shown as "Nom". */
fun groupAttributes(attributes: JsonObject): AttributeGroups {
    val pairs = attributePairs(attributes).filter { it.first != "friendly_name" }
    val (known, others) = pairs.partition { it.first in ATTRIBUTE_LABELS }
    return AttributeGroups(known.map { ATTRIBUTE_LABELS.getValue(it.first) to it.second }.sortedBy { it.first }, others)
}

/**
 * V3.2-22 (G15): a hint for entities sharing a display name (case and accents ignored): the end of the
 * entity_id (after the domain), or the whole entity_id when two of the group have the same end.
 */
fun homonymHints(entities: List<Entity>): Map<String, String> =
    entities.groupBy { fold(displayName(it)) }.values.filter { it.size > 1 }.flatMap { group ->
        val ends = group.groupingBy { it.entityId.substringAfter('.') }.eachCount()
        group.map { e ->
            val end = e.entityId.substringAfter('.')
            e.entityId to (if (ends.getValue(end) > 1) e.entityId else end)
        }
    }.toMap()

/** An entity with its availability (null when /stats is missing or does not know it). */
data class EntityRow(val entity: Entity, val availabilityPct: Double?, val currentlyDown: Boolean)

sealed interface EntityFilter {
    data object All : EntityFilter
    data object Unavailable : EntityFilter
    /** [name] is a Home Assistant domain, or [OTHERS_DOMAIN] for the "Autres" chip. */
    data class Domain(val name: String) : EntityFilter
}

const val OTHERS_DOMAIN = "*others*"
private const val MAX_DOMAIN_CHIPS = 4

private val DOMAIN_LABELS = mapOf(
    "light" to "Lumières",
    "sensor" to "Capteurs",
    "switch" to "Prises",
    "binary_sensor" to "Détecteurs",
    "climate" to "Climatisation",
    "cover" to "Volets",
    "media_player" to "Lecteurs",
    "automation" to "Automatisations",
    "ai_task" to "Tâches IA",
    "alarm_control_panel" to "Alarmes",
    "assist_satellite" to "Satellites vocaux",
    "button" to "Boutons",
    "calendar" to "Calendriers",
    "camera" to "Caméras",
    "conversation" to "Assistants vocaux",
    "date" to "Dates",
    "time" to "Heures",
    "datetime" to "Dates et heures",
    "device_tracker" to "Localisation",
    "event" to "Événements",
    "fan" to "Ventilateurs",
    "humidifier" to "Humidificateurs",
    "image" to "Images",
    "input_boolean" to "Interrupteurs virtuels",
    "input_button" to "Boutons virtuels",
    "input_datetime" to "Dates virtuelles",
    "input_number" to "Nombres virtuels",
    "input_select" to "Listes virtuelles",
    "input_text" to "Textes virtuels",
    "lawn_mower" to "Tondeuses",
    "lock" to "Serrures",
    "notify" to "Notifications",
    "number" to "Réglages numériques",
    "person" to "Personnes",
    "remote" to "Télécommandes",
    "scene" to "Scènes",
    "script" to "Scripts",
    "select" to "Listes de choix",
    "siren" to "Sirènes",
    "stt" to "Reconnaissance vocale",
    "tts" to "Synthèse vocale",
    "wake_word" to "Mots d'activation",
    "sun" to "Soleil",
    "tag" to "Étiquettes NFC",
    "text" to "Textes",
    "todo" to "Listes de tâches",
    "update" to "Mises à jour",
    "vacuum" to "Aspirateurs",
    "valve" to "Vannes",
    "water_heater" to "Chauffe-eau",
    "weather" to "Météo",
    "zone" to "Zones",
)

fun domainLabel(domain: String): String =
    if (domain == OTHERS_DOMAIN) "Autres" else DOMAIN_LABELS[domain] ?: domain

private val TYPE_LABELS = mapOf(
    "light" to "Lumière",
    "sensor" to "Capteur",
    "switch" to "Prise",
    "binary_sensor" to "Détecteur",
    "climate" to "Climatisation",
    "cover" to "Volet",
    "media_player" to "Lecteur",
    "automation" to "Automatisation",
    "ai_task" to "Tâche IA",
    "alarm_control_panel" to "Alarme",
    "assist_satellite" to "Satellite vocal",
    "button" to "Bouton",
    "calendar" to "Calendrier",
    "camera" to "Caméra",
    "conversation" to "Assistant vocal",
    "date" to "Date",
    "time" to "Heure",
    "datetime" to "Date et heure",
    "device_tracker" to "Traceur",
    "event" to "Événement",
    "fan" to "Ventilateur",
    "humidifier" to "Humidificateur",
    "image" to "Image",
    "input_boolean" to "Interrupteur virtuel",
    "input_button" to "Bouton virtuel",
    "input_datetime" to "Date virtuelle",
    "input_number" to "Nombre virtuel",
    "input_select" to "Liste virtuelle",
    "input_text" to "Texte virtuel",
    "lawn_mower" to "Tondeuse",
    "lock" to "Serrure",
    "notify" to "Notification",
    "number" to "Réglage numérique",
    "person" to "Personne",
    "remote" to "Télécommande",
    "scene" to "Scène",
    "script" to "Script",
    "select" to "Liste de choix",
    "siren" to "Sirène",
    "stt" to "Reconnaissance vocale",
    "tts" to "Synthèse vocale",
    "wake_word" to "Mot d'activation",
    "sun" to "Soleil",
    "tag" to "Étiquette NFC",
    "text" to "Texte",
    "todo" to "Liste de tâches",
    "update" to "Mise à jour",
    "vacuum" to "Aspirateur",
    "valve" to "Vanne",
    "water_heater" to "Chauffe-eau",
    "weather" to "Météo",
    "zone" to "Zone",
)

/** Detail "Type" value: French label then the domain, "Prise (switch)"; the bare domain when no label. */
fun typeLabel(domain: String): String = TYPE_LABELS[domain]?.let { "$it ($domain)" } ?: domain

fun mergeAvailability(entities: List<Entity>, stats: List<EntityStats>): List<EntityRow> {
    val byId = stats.associateBy { it.entityId }
    return entities.map { e ->
        val s = byId[e.entityId]
        EntityRow(e, s?.availabilityPct, s?.currentlyDown ?: false)
    }
}

/** Down when Home Assistant says `unavailable` or the agent has an open outage; `unknown` is not an outage. */
fun isUnavailable(r: EntityRow): Boolean =
    r.currentlyDown || r.entity.state == "unavailable"

data class DomainChip(val domain: String, val label: String, val count: Int)

/** The most frequent domains (ties by name), then "Autres" when others remain. */
fun domainChips(rows: List<EntityRow>): List<DomainChip> {
    val counts = rows.groupingBy { it.entity.domain }.eachCount()
    val ranked = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
    val chips = ranked.take(MAX_DOMAIN_CHIPS).map { DomainChip(it.key, domainLabel(it.key), it.value) }
    val rest = ranked.drop(MAX_DOMAIN_CHIPS).sumOf { it.value }
    return if (rest > 0) chips + DomainChip(OTHERS_DOMAIN, domainLabel(OTHERS_DOMAIN), rest) else chips
}

/** Filter chip and search box combined; search covers display name and entity id. */
fun filterRows(
    rows: List<EntityRow>,
    filter: EntityFilter,
    query: String,
    index: Map<String, String> = searchIndex(rows),
): List<EntityRow> {
    val byChip = when (filter) {
        EntityFilter.All -> rows
        EntityFilter.Unavailable -> rows.filter(::isUnavailable)
        is EntityFilter.Domain -> if (filter.name == OTHERS_DOMAIN) {
            val named = domainChips(rows).filter { it.domain != OTHERS_DOMAIN }.map { it.domain }.toSet()
            rows.filter { it.entity.domain !in named }
        } else rows.filter { it.entity.domain == filter.name }
    }
    val q = fold(query.trim())
    if (q.isEmpty()) return byChip
    return byChip.filter { index[it.entity.entityId]?.contains(q) == true }
}

fun unavailableCount(rows: List<EntityRow>): Int = rows.count(::isUnavailable)

/** Groups in the order of their displayed label (accents and case ignored), then domain; rows by name. */
fun groupRowsByDomain(rows: List<EntityRow>): Map<String, List<EntityRow>> {
    val groups = rows.groupBy { it.entity.domain }
    val result = LinkedHashMap<String, List<EntityRow>>()
    groups.keys.sortedWith(compareBy<String> { fold(domainLabel(it)) }.thenBy { it }).forEach { domain ->
        result[domain] = groups.getValue(domain)
            .sortedWith(compareBy<EntityRow> { sortKey(it.entity) }.thenBy { it.entity.entityId })
    }
    return result
}

/** "Indisponible depuis 3 h" for a down entity (since its last change), else the usual state. */
fun rowStateText(r: EntityRow, now: Instant, formatDuration: (Long) -> String): String {
    if (!isUnavailable(r)) return entityStateText(r.entity)
    val since = parseInstantOrNull(r.entity.lastChanged) ?: return "Indisponible"
    return "Indisponible depuis " + formatDuration(Duration.between(since, now).seconds)
}
