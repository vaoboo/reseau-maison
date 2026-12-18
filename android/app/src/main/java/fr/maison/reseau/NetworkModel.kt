package fr.maison.reseau

import androidx.annotation.StringRes
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.withStyle
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlin.math.roundToInt

/**
 * The agent answers `availability_60` as a percentage float (100.0, 99.812) while the UI shows an
 * integer percent: reading it as an Int would reject the payload, so both JSON number shapes are accepted.
 */
object PercentIntSerializer : KSerializer<Int> {
    override val descriptor = PrimitiveSerialDescriptor("PercentInt", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Int): Unit = encoder.encodeInt(value)

    override fun deserialize(decoder: Decoder): Int = decoder.decodeDouble().roundToInt()
}

/** A device from GET /network. VAO-90: IPv4 and the shared customization are added, all optional. */
@Serializable
data class NetworkDevice(
    /** Stable local key (not displayed): derived from the MAC without exposing it in the UI. */
    val key: String = "",
    val name: String,
    val vendor: String? = null,
    val link: String,
    val online: Boolean,
    val unknown: Boolean = false,
    @SerialName("new") val isNew: Boolean = false,
    @SerialName("availability_60")
    @Serializable(with = PercentIntSerializer::class)
    val availability60: Int? = null,
    val component: String? = null,
    /** VAO-90: the device MAC, stable key of the customization (null on an older agent). */
    val mac: String? = null,
    /** VAO-90: last known IPv4 (never IPv6); null when unknown. */
    val ip: String? = null,
    @SerialName("custom_name") val customName: String? = null,
    val icon: String? = null,
    val room: String? = null,
    @SerialName("custom_link") val customLink: String? = null,
    @SerialName("first_seen_at") val firstSeenAt: String? = null,
    @SerialName("last_seen_at") val lastSeenAt: String? = null,
)

@Serializable
data class NetworkCounts(
    val total: Int = 0,
    val wired: Int = 0,
    val wifi: Int = 0,
    @SerialName("new") val new: Int = 0,
    val unknown: Int = 0,
    val silent: Int = 0,
)

@Serializable
data class NetworkResponse(
    val available: Boolean,
    val error: String? = null,
    @SerialName("polled_at") val polledAt: String? = null,
    val counts: NetworkCounts = NetworkCounts(),
    val devices: List<NetworkDevice> = emptyList(),
)

enum class NetworkFilter { All, Wired, Wifi, New }

/** New first, then offline, then name: the order specified for the inventory. Chips filter the effective link (VAO-90). */
fun sortNetworkDevices(devices: List<NetworkDevice>, filter: NetworkFilter = NetworkFilter.All): List<NetworkDevice> {
    val kept = when (filter) {
        NetworkFilter.All -> devices
        NetworkFilter.Wired -> devices.filter { effectiveLink(it) == "wired" }
        NetworkFilter.Wifi -> devices.filter { effectiveLink(it) == "wifi" }
        NetworkFilter.New -> devices.filter { it.isNew }
    }
    return kept.sortedWith(
        compareByDescending<NetworkDevice> { it.isNew }
            .thenBy { it.online }
            .thenBy { it.name.lowercase() },
    )
}

/** VAO-69: offline devices are hidden from the Network screen and from the Home scan card. */
fun onlineNetworkDevices(devices: List<NetworkDevice>): List<NetworkDevice> = devices.filter { it.online }

/**
 * VAO-69: counts recomputed on online devices only (the agent's `counts` field is no longer shown);
 * a device silent for 7 days is offline by definition, so `silent` stays 0.
 * VAO-90: wired/Wi-Fi count the effective link (the customized one when set; `other` is neither).
 */
fun onlineNetworkCounts(devices: List<NetworkDevice>): NetworkCounts {
    val online = onlineNetworkDevices(devices)
    return NetworkCounts(
        total = online.size,
        wired = online.count { effectiveLink(it) == "wired" },
        wifi = online.count { effectiveLink(it) == "wifi" },
        new = online.count { it.isNew },
        unknown = online.count { it.unknown },
        silent = 0,
    )
}

/**
 * VAO-67: the search box combined with the active chip. The folded (lowercase, accent-free) query
 * must appear in the folded displayed name, original name, vendor, IPv4 or room label; a blank query
 * keeps the whole chip-filtered list. The usual inventory order ([sortNetworkDevices]) is preserved.
 * [roomLabels] maps a stored room key to its French label (the screen passes its own list).
 */
fun filterNetworkDevices(
    devices: List<NetworkDevice>,
    filter: NetworkFilter,
    query: String,
    roomLabels: Map<String, String> = emptyMap(),
    selectedRooms: Set<String> = emptySet(),
): List<NetworkDevice> {
    val inRooms = filterByRooms(devices, selectedRooms)
    val q = fold(query.trim())
    if (q.isEmpty()) return sortNetworkDevices(inRooms, filter)
    val matched = inRooms.filter { d ->
        listOfNotNull(
            d.customName?.takeIf { it.isNotBlank() }, d.name, d.vendor, d.ip,
            d.room?.let { roomLabels[it] },
        ).any { fold(it).contains(q) }
    }
    return sortNetworkDevices(matched, filter)
}

/** An unknown or unnamed device never falls back to an address or a raw identifier. */
fun networkDisplayName(device: NetworkDevice, unknownLabel: String): String =
    device.customName?.takeIf { it.isNotBlank() }
        ?: device.name.takeIf { it.isNotBlank() }
        ?: unknownLabel

/** VAO-90: the link actually shown: the user's choice when set, the detected one otherwise. */
fun effectiveLink(device: NetworkDevice): String =
    device.customLink?.takeIf { it.isNotBlank() } ?: device.link

/** VAO-90: the MAC from the payload, or the one embedded in `net:<mac>` by an older agent. */
fun networkMac(device: NetworkDevice): String? =
    device.mac ?: device.component?.takeIf { it.startsWith("net:") }?.removePrefix("net:")

/** VAO-90: a room proposed by the edit sheet: stable key stored on the agent, French label. */
data class NetworkRoom(val key: String, @StringRes val labelRes: Int)

/**
 * VAO-90: the 16 validated rooms in the maquette order (the edit chips). "Sans pièce" is not a
 * room: it is [NETWORK_NO_ROOM] in the list and [R.string.network_room_none] in the sheet.
 */
val NETWORK_ROOMS: List<NetworkRoom> = listOf(
    NetworkRoom("entree", R.string.room_entree),
    NetworkRoom("salon", R.string.room_salon),
    NetworkRoom("salle_a_manger", R.string.room_salle_a_manger),
    NetworkRoom("cuisine", R.string.room_cuisine),
    NetworkRoom("chambre", R.string.room_chambre),
    NetworkRoom("chambre_amis", R.string.room_chambre_amis),
    NetworkRoom("bureau", R.string.room_bureau),
    NetworkRoom("salle_de_bain", R.string.room_salle_de_bain),
    NetworkRoom("wc", R.string.room_wc),
    NetworkRoom("buanderie", R.string.room_buanderie),
    NetworkRoom("garage", R.string.room_garage),
    NetworkRoom("jardin", R.string.room_jardin),
    NetworkRoom("terrasse", R.string.room_terrasse),
    NetworkRoom("cave", R.string.room_cave),
    NetworkRoom("grenier", R.string.room_grenier),
    NetworkRoom("autre", R.string.room_autre),
)

/** VAO-90: the known room for a stored key, or null (an unknown key is kept, only not displayed). */
fun knownRoom(key: String?): NetworkRoom? = NETWORK_ROOMS.firstOrNull { it.key == key }

const val NETWORK_NEW_GROUP = "new"
const val NETWORK_NO_ROOM = ""

/** VAO-90: a group of the Network list: "new", a room key, or [NETWORK_NO_ROOM]. */
data class NetworkGroup(val key: String, val devices: List<NetworkDevice>)

/**
 * VAO-90: "Nouveaux venus" first (new devices are not repeated in their room), then rooms sorted by
 * key (French labels without accents: same order as the labels), then "Sans pièce" last for an
 * empty or unknown room.
 */
fun groupNetworkDevices(devices: List<NetworkDevice>, rooms: List<NetworkRoom> = NETWORK_ROOMS): List<NetworkGroup> {
    val known = rooms.mapTo(HashSet()) { it.key }
    val (new, rest) = devices.partition { it.isNew }
    val byRoom = rest.groupBy { it.room?.takeIf(known::contains) ?: NETWORK_NO_ROOM }
    return buildList {
        if (new.isNotEmpty()) add(NetworkGroup(NETWORK_NEW_GROUP, new))
        byRoom.keys.filter { it != NETWORK_NO_ROOM }.sorted().forEach { add(NetworkGroup(it, byRoom.getValue(it))) }
        byRoom[NETWORK_NO_ROOM]?.let { add(NetworkGroup(NETWORK_NO_ROOM, it)) }
    }
}

/** VAO-96 : clé de pièce d'un appareil (connue, sinon [NETWORK_NO_ROOM] pour vide/inconnue). */
fun roomKeyOf(device: NetworkDevice, rooms: List<NetworkRoom> = NETWORK_ROOMS): String =
    device.room?.takeIf { key -> rooms.any { it.key == key } } ?: NETWORK_NO_ROOM

/** VAO-96 : une puce pièce et son compteur. */
data class RoomChip(val key: String, val count: Int)

/**
 * VAO-96 (règle BA confirmée) : compteur d'une puce pièce = appareils EN LIGNE de cette pièce
 * passant le filtre lien actif, HORS recherche et HORS sélection pièce (cocher une pièce ne
 * change aucun compteur). Ordre des 16 pièces VAO-90, « Sans pièce » en dernier et masquée si vide.
 */
fun roomChips(devices: List<NetworkDevice>, linkFilter: NetworkFilter, rooms: List<NetworkRoom> = NETWORK_ROOMS): List<RoomChip> {
    val linked = sortNetworkDevices(onlineNetworkDevices(devices), linkFilter)
    val counts = linked.groupingBy { roomKeyOf(it, rooms) }.eachCount()
    return buildList {
        rooms.forEach { room -> counts[room.key]?.let { add(RoomChip(room.key, it)) } }
        counts[NETWORK_NO_ROOM]?.let { if (it > 0) add(RoomChip(NETWORK_NO_ROOM, it)) }
    }
}

/** VAO-96 : multi-sélection de pièces ; ensemble vide = aucune restriction (groupes VAO-90 inchangés). */
fun filterByRooms(devices: List<NetworkDevice>, selectedRooms: Set<String>): List<NetworkDevice> =
    if (selectedRooms.isEmpty()) devices else devices.filter { roomKeyOf(it) in selectedRooms }

/** VAO-90: row subtitle, IPv4 in monospace then the link; without an address, the link alone. */
fun networkSubtitle(device: NetworkDevice, linkText: String): AnnotatedString = buildAnnotatedString {
    val ip = device.ip?.takeIf { it.isNotBlank() }
    if (ip != null) {
        withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(ip) }
        append(" · ")
    }
    append(linkText)
}

/** VAO-90: label of a detected link value; an empty or unexpected detection reads "Inconnu". */
@StringRes
fun linkLabelRes(link: String?): Int = when (link) {
    "wired" -> R.string.network_link_wired
    "wifi" -> R.string.network_link_wifi
    "other" -> R.string.network_link_other
    else -> R.string.network_link_unknown
}

/** VAO-90: label of the effective link; any unknown customized value reads "Autre". */
@StringRes
fun effectiveLinkLabelRes(device: NetworkDevice): Int {
    val custom = device.customLink?.takeIf { it.isNotBlank() } ?: return linkLabelRes(device.link)
    return when (custom) {
        "wired" -> R.string.network_link_wired
        "wifi" -> R.string.network_link_wifi
        else -> R.string.network_link_other
    }
}
