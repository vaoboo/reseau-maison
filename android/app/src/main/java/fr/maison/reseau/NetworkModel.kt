package fr.maison.reseau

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

/** A device from GET /network. The address is deliberately absent from the API and from the model. */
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

/** New first, then offline, then name: the order specified for the inventory. */
fun sortNetworkDevices(devices: List<NetworkDevice>, filter: NetworkFilter = NetworkFilter.All): List<NetworkDevice> {
    val kept = when (filter) {
        NetworkFilter.All -> devices
        NetworkFilter.Wired -> devices.filter { it.link == "wired" }
        NetworkFilter.Wifi -> devices.filter { it.link == "wifi" }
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
 */
fun onlineNetworkCounts(devices: List<NetworkDevice>): NetworkCounts {
    val online = onlineNetworkDevices(devices)
    return NetworkCounts(
        total = online.size,
        wired = online.count { it.link == "wired" },
        wifi = online.count { it.link == "wifi" },
        new = online.count { it.isNew },
        unknown = online.count { it.unknown },
        silent = 0,
    )
}

/**
 * VAO-67: the search box combined with the active chip. The folded (lowercase, accent-free) query
 * must appear in the folded name or vendor; a blank query keeps the whole chip-filtered list.
 * The usual inventory order ([sortNetworkDevices]) is preserved on the result.
 */
fun filterNetworkDevices(devices: List<NetworkDevice>, filter: NetworkFilter, query: String): List<NetworkDevice> {
    val q = fold(query.trim())
    if (q.isEmpty()) return sortNetworkDevices(devices, filter)
    val matched = devices.filter {
        fold(it.name).contains(q) || it.vendor?.let(::fold)?.contains(q) == true
    }
    return sortNetworkDevices(matched, filter)
}

/** An unknown or unnamed device never falls back to an address or a raw identifier. */
fun networkDisplayName(device: NetworkDevice, unknownLabel: String): String =
    device.name.takeIf { it.isNotBlank() } ?: unknownLabel
