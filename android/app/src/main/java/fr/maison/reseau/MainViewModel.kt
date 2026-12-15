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

sealed interface MainUiState {
    data object Loading : MainUiState
    data object NotConfigured : MainUiState
    data class Data(val status: StatusResponse) : MainUiState
    data class Unreachable(val lastKnown: StatusResponse?) : MainUiState
    data object Unauthorized : MainUiState
}

class MainViewModel(private val api: AgentApi, val clock: Clock) : ViewModel() {
    private val _state = MutableStateFlow<MainUiState>(MainUiState.Loading)
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var lastKnown: StatusResponse? = null

    private var refreshJob: Job? = null

    /** Serialized: while a refresh is in flight, callers get that same job (no overlapping requests). */
    fun refresh(): Job {
        refreshJob?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch { doRefresh() }.also { refreshJob = it }
    }

    private suspend fun doRefresh() {
        _state.value = when (val r = api.status()) {
            is ApiResult.Ok -> {
                lastKnown = r.value
                MainUiState.Data(r.value)
            }
            // HaUnavailable only comes from /entities; for the status it means the same as unreachable.
            ApiResult.Unreachable, ApiResult.HaUnavailable, ApiResult.NotFound -> MainUiState.Unreachable(lastKnown)
            ApiResult.Unauthorized -> MainUiState.Unauthorized
        }
    }

    class Factory(private val api: AgentApi, private val clock: Clock = Clock.systemUTC()) :
        ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(api, clock) as T
    }
}
