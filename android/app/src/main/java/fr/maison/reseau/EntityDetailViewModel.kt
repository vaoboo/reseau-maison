package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import fr.maison.reseau.ui.Thresholds
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val MAX_OUTAGES_SHOWN = 10

fun endReasonText(reason: String?): String? = when (reason) {
    null -> null
    "recovered" -> "revenue"
    "agent_stopped" -> "agent arrêté pendant la coupure"
    "entity_removed" -> "entité supprimée"
    else -> reason
}

data class OutageItem(val outage: Outage, val ongoing: Boolean, val durationS: Long)

sealed interface StatsPart {
    data object Loading : StatsPart
    data class Data(
        val availabilityPct: Double?,
        val outageCount: Int,
        val totalDowntimeS: Long,
        /** Most recent first, at most [MAX_OUTAGES_SHOWN]. */
        val outages: List<OutageItem>,
        val daily: List<DayPoint>,
        /** Share of the window observed by the agent; null on an older agent. */
        val observedPct: Double? = null,
    ) : StatsPart
    /** The agent answered 404: it does not know this entity. */
    data object NotFound : StatsPart
    /** The agent refused the token (401). */
    data object Unauthorized : StatsPart
    /** No statistics (agent without /stats, entity unknown or agent unreachable). */
    data object Absent : StatsPart
}

data class EntityDetailState(val entity: Entity, val stats: StatsPart)

class EntityDetailViewModel(
    private val api: StatsSource,
    entity: Entity,
    private val clock: Clock = Clock.systemUTC(),
    /** Shared period of Statistics and Entities (VAO-26). */
    private val days: Int = DEFAULT_PERIOD,
) : ViewModel() {
    private val entityId = entity.entityId
    private val _state = MutableStateFlow(EntityDetailState(entity, StatsPart.Loading))
    val state: StateFlow<EntityDetailState> = _state.asStateFlow()

    private var job: Job? = null

    /** Loads once per view model (one view model per opening of the detail window). */
    fun load(): Job = job ?: fetch().also { job = it }

    /** Retry after a failure: shows the loader again and refetches. */
    fun reload(): Job {
        _state.value = _state.value.copy(stats = StatsPart.Loading)
        return fetch().also { job = it }
    }

    private fun fetch(): Job = viewModelScope.launch {
        val part = when (val r = api.statsEntity(entityId, days)) {
            is ApiResult.Ok -> toData(r.value, clock.instant())
            ApiResult.NotFound -> StatsPart.NotFound
            ApiResult.Unauthorized -> StatsPart.Unauthorized
            else -> StatsPart.Absent
        }
        _state.value = _state.value.copy(stats = part)
    }

    class Factory(
        private val api: StatsSource,
        private val entity: Entity,
        private val days: Int = DEFAULT_PERIOD,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = EntityDetailViewModel(api, entity, days = days) as T
    }
}

internal fun toData(d: EntityDetailStats, now: Instant): StatsPart.Data =
    toData(d.outages, d.availabilityPct, d.observedPct, d.daily, now)

/** VAO-90 : même corps pour le détail d'un composant réseau (surcharge de [toData]). */
internal fun toData(d: ComponentDetailStats, now: Instant): StatsPart.Data =
    toData(d.outages, d.availabilityPct, d.observedPct, d.daily, now)

private fun toData(
    outages: List<Outage>,
    availabilityPct: Double?,
    observedPct: Double?,
    daily: List<DayPoint>,
    now: Instant,
): StatsPart.Data {
    val items = outages.map { o ->
        val start = parseInstantOrNull(o.startedAt)
        val end = o.endedAt?.let(::parseInstantOrNull) ?: now.takeIf { o.endedAt == null }
        val secs = if (start != null && end != null) Duration.between(start, end).seconds.coerceAtLeast(0) else 0L
        OutageItem(o, ongoing = o.endedAt == null, durationS = secs)
    }
    val recent = items.sortedByDescending { parseInstantOrNull(it.outage.startedAt) ?: Instant.MIN }
    return StatsPart.Data(
        availabilityPct = availabilityPct,
        outageCount = items.size,
        totalDowntimeS = items.sumOf { it.durationS },
        outages = recent.take(MAX_OUTAGES_SHOWN),
        daily = daily,
        observedPct = observedPct,
    )
}
