package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EntityListState {
    data object Loading : EntityListState
    data class Data(val entities: List<Entity>) : EntityListState
    data object Unreachable : EntityListState
    data object HaUnavailable : EntityListState
    data object Unauthorized : EntityListState
}

class EntityListViewModel(private val api: AgentApi) : ViewModel() {
    private val _state = MutableStateFlow<EntityListState>(EntityListState.Loading)
    val state: StateFlow<EntityListState> = _state.asStateFlow()

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private var job: Job? = null

    fun setQuery(q: String) {
        _query.value = q
    }

    private var loadedOpening: Int? = null

    /**
     * Loads once per [opening] number: calling again with the same number (recomposition, rotation)
     * keeps the current result; a new number discards any old result and reloads.
     */
    fun loadForOpening(opening: Int): Job {
        job?.takeIf { loadedOpening == opening }?.let { return it }
        job?.cancel()
        loadedOpening = opening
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
        _state.value = when (val r = api.entities()) {
            is ApiResult.Ok -> EntityListState.Data(r.value)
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
