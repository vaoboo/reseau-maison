package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import java.time.Clock
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * VAO-90 : 60 jours par défaut. La période partagée de l'app (7 jours depuis VAO-87) ne s'applique
 * pas ici : le sélecteur de la fiche n'offre que 30 et 60 jours.
 */
const val NETWORK_DETAIL_DEFAULT_DAYS = 60

data class NetworkDetailState(
    val days: Int = NETWORK_DETAIL_DEFAULT_DAYS,
    val stats: StatsPart = StatsPart.Loading,
)

/** VAO-90 : détail d'un appareil réseau, lu sur GET /stats/components/{id}. */
class NetworkDetailViewModel(
    private val api: ComponentStatsSource,
    private val component: String,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    private val _state = MutableStateFlow(NetworkDetailState())
    val state: StateFlow<NetworkDetailState> = _state.asStateFlow()

    private var job: Job? = null

    /** Charge la période demandée ; un chargement en cours n'est pas doublé. */
    fun load(days: Int = NETWORK_DETAIL_DEFAULT_DAYS): Job {
        job?.takeIf { it.isActive }?.let { return it }
        _state.value = NetworkDetailState(days, StatsPart.Loading)
        return viewModelScope.launch { fetch(days) }.also { job = it }
    }

    /** Change de période (30 ou 60) : annule un chargement en cours et relit. */
    fun selectPeriod(days: Int): Job {
        job?.cancel()
        _state.value = _state.value.copy(days = days, stats = StatsPart.Loading)
        return viewModelScope.launch { fetch(days) }.also { job = it }
    }

    /** Relance la même période après un échec. */
    fun reload(): Job = selectPeriod(_state.value.days)

    private suspend fun fetch(days: Int) {
        val part = when (val r = api.statsComponent(component, days)) {
            is ApiResult.Ok -> toData(r.value, clock.instant())
            ApiResult.NotFound -> StatsPart.NotFound
            ApiResult.Unauthorized -> StatsPart.Unauthorized
            else -> StatsPart.Absent
        }
        _state.value = NetworkDetailState(days, part)
    }

    class Factory(private val api: ComponentStatsSource, private val component: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = NetworkDetailViewModel(api, component) as T
    }
}
