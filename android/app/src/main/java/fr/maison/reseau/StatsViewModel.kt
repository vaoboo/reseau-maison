package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import fr.maison.reseau.ui.Thresholds
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface StatsUiState {
    data object Loading : StatsUiState
    /**
     * [watch]: the least reliable entities of the period ("À surveiller"), empty when /stats/entities fails.
     * [watchTotal]: every entity with at least one outage (V3.5, VAO-19) still listed by Home Assistant
     * (VAO-73: same set as the Entités "Avec coupures" chip), before the five-row cut of [watch].
     */
    data class Data(
        val period: Int,
        val components: ComponentsStats,
        val box: BoxStats,
        val watch: List<EntityStats> = emptyList(),
        val watchTotal: Int = watch.size,
    ) : StatsUiState
    data class Unreachable(val lastKnown: Data?) : StatsUiState
    data object Unavailable : StatsUiState   // agent without /stats (404)
    data object Unauthorized : StatsUiState
}

/** [avgDownMbps7]: average traffic (not a line rate); [lineDownMbps7]: highest line rate over 7 days, null on an older agent. */
data class HomeKpis(val boxAvailability30: Double?, val avgDownMbps7: Double?, val lineDownMbps7: Double? = null)

/** Entities with at least one outage, least available first (then entity id), [n] at most; unknown availability left out. */
fun watchList(stats: List<EntityStats>, n: Int = 5): List<EntityStats> =
    stats.filter { it.outageCount >= 1 && it.availabilityPct != null }
        .sortedWith(compareBy<EntityStats> { it.availabilityPct }.thenBy { it.entityId })
        .take(n)

class StatsViewModel(private val api: StatsSource) : ViewModel() {
    private val _uiState = MutableStateFlow<StatsUiState>(StatsUiState.Loading)
    val uiState: StateFlow<StatsUiState> = _uiState.asStateFlow()

    private val _homeKpis = MutableStateFlow<HomeKpis?>(null)
    val homeKpis: StateFlow<HomeKpis?> = _homeKpis.asStateFlow()

    private val _selectedPeriod = MutableStateFlow(Thresholds.DEFAULT_PERIOD)
    /** The period the user picked, even while its fetch is pending or has failed. */
    val selectedPeriod: StateFlow<Int> = _selectedPeriod.asStateFlow()

    private var lastKnown: StatsUiState.Data? = null
    private var refreshJob: Job? = null
    private var kpiJob: Job? = null

    /**
     * Serialized: while a refresh is in flight, callers get that same job. [period] is the shared period of
     * MainNav (VAO-26): a new one cancels the flight and is used by the next series; null keeps the current one.
     */
    fun refresh(period: Int? = null): Job {
        if (period != null && period in Thresholds.PERIODS && period != _selectedPeriod.value) {
            _selectedPeriod.value = period
            refreshJob?.cancel()
        }
        refreshJob?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch { doRefresh() }.also { refreshJob = it }
    }

    /** Ignores periods outside [Thresholds.PERIODS]; keeps the old content while loading. */
    fun selectPeriod(days: Int): Job? {
        if (days !in Thresholds.PERIODS) return null
        _selectedPeriod.value = days
        refreshJob?.cancel()
        return refresh()
    }

    /** Tab content: components + box for the selected period. */
    private suspend fun doRefresh() = coroutineScope {
        val days = _selectedPeriod.value
        val components = async { api.statsComponents(days) }
        val box = async { api.statsBox(days) }
        val entities = async { api.statsEntities(days, Thresholds.ENTITIES_LIMIT) }
        // VAO-73: the current HA list, so the link counts the same entities as the Entités chip.
        val haIds = async { api.entityIds() }
        val c = components.await()
        val b = box.await()
        val entityStats = (entities.await() as? ApiResult.Ok)?.value?.entities.orEmpty()
        val knownIds = haIds.await()
        val watch = watchList(entityStats)
        _uiState.value = when {
            c is ApiResult.Ok && b is ApiResult.Ok ->
                // V3.5 (VAO-19): the link counts every entity with an outage, not the five rows of the card.
                // VAO-73: only those still in /entities, as the "Avec coupures" chip does.
                StatsUiState.Data(days, c.value, b.value, watch, watchTotalCount(entityStats, knownIds)).also { lastKnown = it }
            c is ApiResult.Unauthorized || b is ApiResult.Unauthorized -> StatsUiState.Unauthorized
            c is ApiResult.NotFound || b is ApiResult.NotFound -> StatsUiState.Unavailable
            else -> StatsUiState.Unreachable(lastKnown)
        }
    }

    /** Home KPIs (box 30 d + box 7 d): called when Home opens and on manual retry, never in a loop. */
    fun refreshKpis(): Job {
        kpiJob?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch { doRefreshKpis() }.also { kpiJob = it }
    }

    // A KPI failure leaves homeKpis unchanged and never touches uiState.
    private suspend fun doRefreshKpis() = coroutineScope {
        val kpiBox = async { api.statsBox(Thresholds.HOME_BOX_DAYS) }
        val kpiSpeed = async { api.statsBox(Thresholds.HOME_SPEED_DAYS) }
        val k30 = kpiBox.await()
        val k7 = kpiSpeed.await()
        if (k30 is ApiResult.Ok && k7 is ApiResult.Ok) {
            _homeKpis.value = HomeKpis(
                boxAvailability30 = k30.value.availability?.availabilityPct,
                avgDownMbps7 = k7.value.speeds.summary?.rateDown?.avg,
                lineDownMbps7 = k7.value.speeds.summary?.lineDown?.max,
            )
        }
    }

    class Factory(private val api: StatsSource) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StatsViewModel(api) as T
    }
}
