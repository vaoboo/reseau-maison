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

sealed interface EntityListState {
    data object Loading : EntityListState
    /** [devicesKnown]: group by Home Assistant device (V3.4, VAO-6), else by type as in V3.3. */
    data class Data(val rows: List<EntityRow>, val devicesKnown: Boolean = false) : EntityListState
    data object Unreachable : EntityListState
    data object HaUnavailable : EntityListState
    data object Unauthorized : EntityListState
}

class EntityListViewModel(private val api: AgentApi) : ViewModel() {
    private val _state = MutableStateFlow<EntityListState>(EntityListState.Loading)
    val state: StateFlow<EntityListState> = _state.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow<EntityFilter>(EntityFilter.All)
    val filter: StateFlow<EntityFilter> = _filter.asStateFlow()

    private var job: Job? = null

    fun setQuery(q: String) {
        _query.value = q
    }

    fun setFilter(f: EntityFilter) {
        _filter.value = f
    }

    private var loadedOpening: Int? = null

    /**
     * Loads once per [opening] number: calling again with the same number (recomposition, rotation)
     * keeps the current result (and the search); a new number discards any old result, clears the search,
     * sets the chip to [filter] ("Toutes" unless opened from "Voir tout") and reloads.
     */
    fun loadForOpening(opening: Int, filter: EntityFilter = EntityFilter.All): Job {
        job?.takeIf { loadedOpening == opening }?.let { return it }
        job?.cancel()
        loadedOpening = opening
        _filter.value = filter
        _query.value = ""
        _state.value = EntityListState.Loading
        return start()
    }

    /** Manual reload after an error. */
    fun retry(): Job {
        job?.takeIf { it.isActive }?.let { return it }
        _state.value = EntityListState.Loading
        return start()
    }

    private fun start(): Job = viewModelScope.launch {
        // Both calls in parallel; a /stats failure (404, unreachable) only drops the availability.
        val (entities, stats) = coroutineScope {
            val e = async { api.entities() }
            val s = async { api.statsEntities(Thresholds.DEFAULT_PERIOD, Thresholds.ENTITIES_LIMIT) }
            e.await() to s.await()
        }
        _state.value = when (val r = entities) {
            is ApiResult.Ok -> EntityListState.Data(
                mergeAvailability(r.value.entities, (stats as? ApiResult.Ok)?.value?.entities.orEmpty()),
                r.value.devicesKnown,
            )
            ApiResult.Unreachable, ApiResult.NotFound -> EntityListState.Unreachable
            ApiResult.Unauthorized -> EntityListState.Unauthorized
            ApiResult.HaUnavailable -> EntityListState.HaUnavailable
        }
    }.also { job = it }

    class Factory(private val api: AgentApi) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = EntityListViewModel(api) as T
    }
}
