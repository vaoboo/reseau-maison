package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * VAO-76 : sélection de suivi de CET appareil, stockée par l'agent.
 * L'état affiché ne change qu'après confirmation de l'agent : en cas d'échec,
 * la sélection reste celle d'avant et « Réessayer » rejoue la sélection voulue.
 */
class FollowedViewModel(
    private val api: FollowedSource,
    private val deviceId: String,
) : ViewModel() {
    private val _state = MutableStateFlow(FollowedUi())
    val state: StateFlow<FollowedUi> = _state.asStateFlow()

    private var loadJob: Job? = null

    /** Charge la sélection ; un chargement terminé (réussi ou en échec) peut être relancé. */
    fun load(): Job {
        loadJob?.takeIf { it.isActive }?.let { return it }
        return viewModelScope.launch {
            _state.value = when (val r = api.followed(deviceId)) {
                is ApiResult.Ok -> FollowedUi(r.value.entityIds.toSet())
                else -> FollowedUi(failed = true)
            }
        }.also { loadJob = it }
    }

    /** Bascule l'entité ; ignoré tant qu'un enregistrement est en cours ou sans sélection chargée. */
    fun toggle(entityId: String): Job? {
        val current = _state.value
        val ids = current.ids ?: return null
        if (current.saving) return null
        return save(toggled(ids, entityId), previous = ids)
    }

    /** Rejoue la sélection voulue après un échec, ou recharge après un échec de chargement. */
    fun retry(): Job? {
        val current = _state.value
        if (current.saving) return null
        val pending = current.pending
        val ids = current.ids
        return when {
            pending != null && ids != null -> save(pending, previous = ids)
            ids == null -> load() // échec du chargement initial (agent 404 ou injoignable) : recharger
            else -> null
        }
    }

    private fun save(next: Set<String>, previous: Set<String>): Job = viewModelScope.launch {
        _state.value = _state.value.copy(saving = true, failed = false, pending = next)
        _state.value = when (val r = api.putFollowed(deviceId, next)) {
            is ApiResult.Ok -> FollowedUi(r.value.entityIds.toSet())
            else -> FollowedUi(ids = previous, failed = true, pending = next)
        }
    }

    class Factory(private val api: FollowedSource, private val deviceId: String) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = FollowedViewModel(api, deviceId) as T
    }
}
