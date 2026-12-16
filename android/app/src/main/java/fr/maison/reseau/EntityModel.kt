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

private val HTML_ENTITY = Regex("&(#[0-9]+|#[xX][0-9a-fA-F]+|amp|quot|lt|gt|nbsp);")

/**
 * VAO-32: Home Assistant escapes entity and device names as HTML (`50&quot; QLED`). Entities are decoded once,
 * in a single pass, so `&amp;quot;` gives `&quot;` and never `"`. Unknown entities are left as sent.
 */
fun decodeHtmlEntities(value: String): String {
    if ('&' !in value) return value
    return HTML_ENTITY.replace(value) { m ->
        val body = m.groupValues[1]
        when (body) {
            "amp" -> "&"
            "quot" -> "\""
            "lt" -> "<"
            "gt" -> ">"
            "nbsp" -> "\u00A0"
            else -> {
                val codePoint = if (body.startsWith("#x") || body.startsWith("#X")) {
                    body.substring(2).toIntOrNull(16)
                } else {
                    body.substring(1).toIntOrNull()
                }
                if (codePoint != null && Character.isValidCodePoint(codePoint)) String(Character.toChars(codePoint)) else m.value
            }
        }
    }
}

fun displayName(e: Entity): String = decodeHtmlEntities(e.friendlyName ?: e.entityId)

/** R1 (VAO-29) : le titre est l'identifiant quand l'entité n'a pas de nom - la coupure va au milieu. */
fun cutTitleInTheMiddle(entity: Entity): Boolean = entity.friendlyName.isNullOrBlank()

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

/** Lower case without accents, for the search. Shared with the network search (VAO-67). */
internal fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(COMBINING_MARKS, "").lowercase(Locale.ROOT)

/** entityId -> folded "name\nid", computed once per data set so typing does not re-fold every row. */
fun searchIndex(rows: List<EntityRow>): Map<String, String> =
    rows.associate {
        it.entity.entityId to fold(decodeHtmlEntities(it.entity.friendlyName ?: "") + "\n" + it.entity.entityId)
    }

fun filterEntities(entities: List<Entity>, query: String): List<Entity> {
    val q = fold(query.trim())
    if (q.isEmpty()) return entities
    return entities.filter {
        fold(it.entityId).contains(q) || it.friendlyName?.let { name -> fold(decodeHtmlEntities(name)).contains(q) } == true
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
fun homonymHints(entities: List<Entity>, nameOf: (Entity) -> String = ::displayName): Map<String, String> =
    entities.groupBy { fold(nameOf(it)) }.values.filter { it.size > 1 }.flatMap { group ->
        val ends = group.groupingBy { it.entityId.substringAfter('.') }.eachCount()
        group.map { e ->
            val end = e.entityId.substringAfter('.')
            e.entityId to (if (ends.getValue(end) > 1) e.entityId else end)
        }
    }.toMap()

/** An entity with its availability (null when /stats is missing or does not know it) and its outage count. */
data class EntityRow(
    val entity: Entity,
    val availabilityPct: Double?,
    val currentlyDown: Boolean,
    val outageCount: Int = 0,
)

/**
 * V3.4 (VAO-6): availability family of the chips; [All] when no chip of this family is checked.
 * V3.5 (VAO-19): [WithOutage], entities with at least one outage on the period.
 */
enum class Availability { All, Unavailable, Available, WithOutage }

/**
 * V3.4 (VAO-6): the two chip families, combined. [type] is a Home Assistant domain, [BUTTONS_TYPE] for "Boutons"
 * (`button` and `input_button`), [OTHERS_DOMAIN] for "Autres", or null for every type.
 */
data class EntityFilter(val availability: Availability = Availability.All, val type: String? = null) {
    /** "Toutes" is checked when no chip of either family is. */
    val isAll: Boolean get() = availability == Availability.All && type == null

    companion object {
        val All = EntityFilter()
        val Unavailable = EntityFilter(Availability.Unavailable)
        /** V3.5 (VAO-19): "Avec coupures", destination of the "Voir tout" link of À surveiller. */
        val WithOutage = EntityFilter(Availability.WithOutage)
    }
}

/** V3.4 (VAO-6): chips set at each opening of the Entities tab (tab, rail, "Voir tout"): "Indisponibles", no type. */
val OPENING_FILTER = EntityFilter.Unavailable

/** Message of an empty list. */
enum class EmptyMessage { NoUnavailable, NoMatch }

/** "Aucune entité indisponible" on "Indisponibles" without search (whatever the type), else "Aucune entité ne correspond". */
fun emptyListMessage(filter: EntityFilter, query: String): EmptyMessage = when {
    filter.availability == Availability.Unavailable && query.isBlank() -> EmptyMessage.NoUnavailable
    // V3.5 (VAO-19): "Avec coupures" without result uses the generic filter message (with "Voir toutes les entités").
    else -> EmptyMessage.NoMatch
}

/** Tapping the checked availability chip unchecks it; tapping another one replaces it. The type stays. */
fun EntityFilter.toggleAvailability(a: Availability): EntityFilter =
    copy(availability = if (availability == a) Availability.All else a)

/** Same rule for the type family; the availability stays. */
fun EntityFilter.toggleType(t: String): EntityFilter = copy(type = if (type == t) null else t)

const val OTHERS_DOMAIN = "*others*"
const val BUTTONS_TYPE = "*buttons*"
private val BUTTON_DOMAINS = setOf("button", "input_button")

/** Chips shown first, in this order, when such entities exist (V3.4, VAO-6). */
private val PRIORITY_TYPES = listOf(BUTTONS_TYPE, "cover", "binary_sensor")
private const val MAX_FREQUENT_CHIPS = 3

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

fun domainLabel(domain: String): String = when (domain) {
    OTHERS_DOMAIN -> "Autres"
    BUTTONS_TYPE -> "Boutons"
    else -> DOMAIN_LABELS[domain] ?: domain
}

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
        EntityRow(e, s?.availabilityPct, s?.currentlyDown ?: false, s?.outageCount ?: 0)
    }
}

/** Down when Home Assistant says `unavailable` or the agent has an open outage; `unknown` is not an outage. */
fun isUnavailable(r: EntityRow): Boolean =
    r.currentlyDown || r.entity.state == "unavailable"

data class TypeChip(val type: String, val label: String)

/** Puces fixes avant les puces de type : Toutes, Indisponibles, Disponibles, Avec coupures et le séparateur. */
const val TYPE_CHIP_FIXED_COUNT = 5

/** Position de la puce de type cochée dans la rangée (après les puces fixes, séparateur compris). */
fun typeChipIndex(type: String?, chips: List<TypeChip>): Int? {
    if (type == null) return null
    val index = chips.indexOfFirst { it.type == type }
    return if (index < 0) null else index + TYPE_CHIP_FIXED_COUNT
}

/** The chip type of a domain: "Boutons" gathers `button` and `input_button`. */
private fun chipType(domain: String): String = if (domain in BUTTON_DOMAINS) BUTTONS_TYPE else domain

/**
 * V3.4 (VAO-6): "Boutons", "Volets", "Détecteurs" when such entities exist, then the three most frequent other
 * types (ties by domain), then "Autres" when types remain.
 */
fun typeChips(rows: List<EntityRow>): List<TypeChip> {
    val counts = rows.groupingBy { chipType(it.entity.domain) }.eachCount()
    val priority = PRIORITY_TYPES.filter { it in counts }
    val ranked = counts.entries.filter { it.key !in PRIORITY_TYPES }
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .map { it.key }
    val types = priority + ranked.take(MAX_FREQUENT_CHIPS)
    val chips = types.map { TypeChip(it, domainLabel(it)) }
    return if (ranked.size > MAX_FREQUENT_CHIPS) chips + TypeChip(OTHERS_DOMAIN, domainLabel(OTHERS_DOMAIN)) else chips
}

/** Whether [r] belongs to the type chip [type] (null: every type); "Autres" is every type without its own chip. */
fun matchesType(r: EntityRow, type: String?, chips: List<TypeChip>): Boolean {
    val t = chipType(r.entity.domain)
    return when (type) {
        null -> true
        OTHERS_DOMAIN -> chips.none { it.type == t }
        else -> t == type
    }
}

private fun matchesAvailability(r: EntityRow, a: Availability): Boolean = when (a) {
    Availability.All -> true
    Availability.Unavailable -> isUnavailable(r)
    Availability.Available -> !isUnavailable(r)
    // V3.5 (VAO-19): same rule as the À surveiller card (at least one outage on the period).
    Availability.WithOutage -> r.outageCount >= 1
}

/** Both chip families and the search box combined; search covers display name and entity id. */
fun filterRows(
    rows: List<EntityRow>,
    filter: EntityFilter,
    query: String,
    index: Map<String, String> = searchIndex(rows),
    chips: List<TypeChip> = typeChips(rows),
): List<EntityRow> {
    val byChips = rows.filter { matchesAvailability(it, filter.availability) && matchesType(it, filter.type, chips) }
    val q = fold(query.trim())
    if (q.isEmpty()) return byChips
    return byChips.filter { index[it.entity.entityId]?.contains(q) == true }
}

/** Counts of the chips: "Indisponibles · N", "Disponibles · M" and "Avec coupures · K" (V3.5, VAO-19), rows of the chosen type chip, whatever the search. */
data class AvailabilityCounts(val unavailable: Int, val available: Int, val withOutage: Int = 0)

fun availabilityCounts(rows: List<EntityRow>, type: String?, chips: List<TypeChip> = typeChips(rows)): AvailabilityCounts {
    val ofType = rows.filter { matchesType(it, type, chips) }
    val down = ofType.count(::isUnavailable)
    return AvailabilityCounts(down, ofType.size - down, ofType.count { matchesAvailability(it, Availability.WithOutage) })
}

/** V3.5 (VAO-20): résumé du panneau droit d'Entités (tablette) pour la liste affichée. */
data class PickSummary(val filtered: Int, val unavailable: Int)

/**
 * V3.5 (VAO-20): nombre d'entités affichées (puces + recherche) et, parmi elles, celles indisponibles.
 * Même règle de filtrage que la liste (`filterRows`).
 */
fun pickEntitySummary(
    rows: List<EntityRow>,
    filter: EntityFilter,
    query: String,
    index: Map<String, String> = searchIndex(rows),
    chips: List<TypeChip> = typeChips(rows),
): PickSummary {
    val filtered = filterRows(rows, filter, query, index, chips)
    return PickSummary(filtered.size, filtered.count(::isUnavailable))
}

/** V3.4 (VAO-6): a row of a group, with the name shown in the list and the homonym hint (VAO-8 line). */
data class GroupedRow(val row: EntityRow, val title: String, val hint: String?)

/** A header "[label] · N" and its rows; [key] is "device:<id>", "nodevice" or "domain:<domain>". */
data class EntityGroup(val key: String, val label: String, val rows: List<GroupedRow>)

private const val NO_DEVICE_KEY = "nodevice"
private const val NAME_SEPARATORS = "-_:·/–—"

private fun isNameSeparator(ch: Char): Boolean = ch.isWhitespace() || ch in NAME_SEPARATORS

/**
 * V3.4 (VAO-6): [name] without [device] at its start (accents and case ignored) when a space or a separator follows,
 * first letter in capital ("Caméra garage Mouvement" → "Mouvement"); the full name when it does not start so, or
 * when nothing would remain.
 */
fun shortName(name: String, device: String): String {
    val d = fold(device.trim())
    if (d.isEmpty()) return name
    for (k in 1..name.length) {
        val head = fold(name.substring(0, k))
        if (head.length > d.length) break
        if (head != d) continue
        val rest = name.substring(k)
        if (rest.isEmpty() || !isNameSeparator(rest[0])) return name
        val short = rest.trimStart(::isNameSeparator)
        return if (short.isEmpty()) name else short.replaceFirstChar { it.titlecase(Locale.FRENCH) }
    }
    return name
}

private fun deviceOf(e: Entity): Pair<String, String>? {
    val id = e.deviceId ?: return null
    val name = e.deviceName?.takeIf { it.isNotBlank() } ?: return null
    return id to name
}

private fun sortedRows(rows: List<GroupedRow>): List<GroupedRow> =
    rows.sortedWith(compareBy<GroupedRow> { fold(it.title) }.thenBy { it.row.entity.entityId })

/**
 * V3.4 (VAO-6): groups by Home Assistant device when [devicesKnown] (alphabetical, accents and case ignored, then
 * device id; entities without device in "[noDeviceLabel]", last), rows by short name, homonyms within each group.
 * Otherwise the V3.3 groups by type: displayed label then domain, full names, homonyms over the whole list.
 */
fun groupRows(rows: List<EntityRow>, devicesKnown: Boolean, noDeviceLabel: String = "Sans appareil"): List<EntityGroup> {
    if (!devicesKnown) {
        val hints = homonymHints(rows.map { it.entity })
        val byDomain = rows.groupBy { it.entity.domain }
        return byDomain.keys.sortedWith(compareBy<String> { fold(domainLabel(it)) }.thenBy { it }).map { domain ->
            val list = byDomain.getValue(domain).map { GroupedRow(it, displayName(it.entity), hints[it.entity.entityId]) }
            EntityGroup("domain:$domain", domainLabel(domain), sortedRows(list))
        }
    }
    val byDevice = rows.groupBy { deviceOf(it.entity) }
    fun group(key: String, label: String, list: List<EntityRow>, device: String?): EntityGroup {
        val titles = list.associate { it.entity.entityId to (device?.let { d -> shortName(displayName(it.entity), d) } ?: displayName(it.entity)) }
        val hints = homonymHints(list.map { it.entity }) { titles.getValue(it.entityId) }
        return EntityGroup(key, label, sortedRows(list.map { GroupedRow(it, titles.getValue(it.entity.entityId), hints[it.entity.entityId]) }))
    }
    val devices = byDevice.keys.filterNotNull()
        .sortedWith(compareBy<Pair<String, String>> { fold(decodeHtmlEntities(it.second)) }.thenBy { it.first })
        .map { (id, rawName) ->
            val name = decodeHtmlEntities(rawName)
            group("device:$id", name, byDevice.getValue(id to rawName), name)
        }
    val none = byDevice[null]?.let { listOf(group(NO_DEVICE_KEY, noDeviceLabel, it, null)) }.orEmpty()
    return devices + none
}

/** The groups with only the rows whose entity id is in [kept]; a group left empty is dropped. */
fun filterGroups(groups: List<EntityGroup>, kept: Set<String>): List<EntityGroup> =
    groups.mapNotNull { g ->
        val rows = g.rows.filter { it.row.entity.entityId in kept }
        if (rows.isEmpty()) null else g.copy(rows = rows)
    }

/** "Indisponible depuis 3 h" for a down entity (since its last change), else the usual state. */
fun rowStateText(r: EntityRow, now: Instant, formatDuration: (Long) -> String): String {
    if (!isUnavailable(r)) return entityStateText(r.entity)
    val since = parseInstantOrNull(r.entity.lastChanged) ?: return "Indisponible"
    return "Indisponible depuis " + formatDuration(Duration.between(since, now).seconds)
}
