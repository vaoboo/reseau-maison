package fr.maison.reseau

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DayPoint(
    val date: String,
    @SerialName("availability_pct") val availabilityPct: Double? = null,
)

@Serializable
data class ComponentStats(
    val id: String,
    val label: String = "",
    @SerialName("availability_pct") val availabilityPct: Double? = null,
    @SerialName("outage_count") val outageCount: Int = 0,
    @SerialName("total_downtime_s") val totalDowntimeS: Long = 0,
    @SerialName("longest_outage_s") val longestOutageS: Long = 0,
    val daily: List<DayPoint> = emptyList(),
)

@Serializable
data class ComponentsStats(
    @SerialName("generated_at") val generatedAt: String,
    val days: Int,
    @SerialName("observed_pct") val observedPct: Double? = null,
    val components: List<ComponentStats> = emptyList(),
)

@Serializable
data class Range(val avg: Double? = null, val min: Double? = null, val max: Double? = null)

@Serializable
data class SpeedDay(
    val date: String,
    @SerialName("rate_down_mbps") val rateDown: Range? = null,
    @SerialName("rate_up_mbps") val rateUp: Range? = null,
    @SerialName("line_down_mbps") val lineDown: Range? = null,
    @SerialName("line_up_mbps") val lineUp: Range? = null,
)

@Serializable
data class SpeedSummary(
    @SerialName("rate_down_mbps") val rateDown: Range? = null,
    @SerialName("rate_up_mbps") val rateUp: Range? = null,
    @SerialName("line_down_mbps") val lineDown: Range? = null,
    @SerialName("line_up_mbps") val lineUp: Range? = null,
    /** VAO-23: sampled_at of the downstream peak; null without measure or with an old agent. */
    @SerialName("max_at") val maxAt: String? = null,
)

@Serializable
data class Speeds(val summary: SpeedSummary? = null, val daily: List<SpeedDay> = emptyList())

@Serializable
data class BoxStats(
    val days: Int,
    val availability: ComponentStats? = null,
    val speeds: Speeds = Speeds(),
)

@Serializable
data class EntityStats(
    @SerialName("entity_id") val entityId: String,
    @SerialName("friendly_name") val friendlyName: String? = null,
    val domain: String = "",
    @SerialName("availability_pct") val availabilityPct: Double? = null,
    @SerialName("outage_count") val outageCount: Int = 0,
    @SerialName("longest_outage_s") val longestOutageS: Long = 0,
    @SerialName("currently_down") val currentlyDown: Boolean = false,
)

@Serializable
data class EntitiesStats(val total: Int = 0, val entities: List<EntityStats> = emptyList())

/** V3.5 (VAO-19): entities with at least one outage on the period (the À surveiller rule), before the five-row cut. */
fun watchTotalCount(stats: List<EntityStats>): Int = stats.count { it.outageCount >= 1 }

@Serializable
data class Outage(
    @SerialName("started_at") val startedAt: String,
    /** null: outage still ongoing. */
    @SerialName("ended_at") val endedAt: String? = null,
    @SerialName("end_reason") val endReason: String? = null,
)

@Serializable
data class EntityDetailStats(
    @SerialName("entity_id") val entityId: String = "",
    @SerialName("friendly_name") val friendlyName: String? = null,
    @SerialName("availability_pct") val availabilityPct: Double? = null,
    @SerialName("observed_pct") val observedPct: Double? = null,
    val outages: List<Outage> = emptyList(),
    val daily: List<DayPoint> = emptyList(),
)
