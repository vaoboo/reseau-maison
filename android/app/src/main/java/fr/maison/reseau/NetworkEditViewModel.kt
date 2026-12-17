package fr.maison.reseau

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** VAO-90 : échec d'enregistrement, traduit en message par la feuille. */
enum class NetworkSaveError { Unreachable, Unauthorized, NotFound }

data class NetworkEditUi(
    val draft: EditDraft,
    val saving: Boolean = false,
    val error: NetworkSaveError? = null,
    val saved: NetworkProfile? = null,
)

/**
 * VAO-90 : enregistre la personnalisation d'un appareil sur l'agent.
 * En échec le brouillon reste intact (rien n'est perdu) ; un seul envoi à la fois.
 */
class NetworkEditViewModel(
    private val api: NetworkWriteSource,
    private val mac: String,
    initial: EditDraft,
) : ViewModel() {
    private val _state = MutableStateFlow(NetworkEditUi(initial))
    val state: StateFlow<NetworkEditUi> = _state.asStateFlow()

    private var job: Job? = null

    /** Met à jour le brouillon ; une nouvelle saisie efface le bandeau d'échec. */
    fun update(draft: EditDraft) {
        _state.value = _state.value.copy(draft = draft, error = null)
    }

    /** Envoie le brouillon ; ignoré tant qu'un envoi est en cours. */
    fun save(): Job {
        job?.takeIf { it.isActive }?.let { return it }
        val draft = _state.value.draft
        _state.value = _state.value.copy(saving = true, error = null)
        return viewModelScope.launch {
            _state.value = when (val r = api.putNetworkDevice(mac, draft.toBody())) {
                is ApiResult.Ok -> _state.value.copy(saving = false, saved = r.value)
                ApiResult.Unauthorized -> _state.value.copy(saving = false, error = NetworkSaveError.Unauthorized)
                ApiResult.NotFound -> _state.value.copy(saving = false, error = NetworkSaveError.NotFound)
                else -> _state.value.copy(saving = false, error = NetworkSaveError.Unreachable)
            }
        }.also { job = it }
    }

    class Factory(
        private val api: NetworkWriteSource,
        private val mac: String,
        private val initial: EditDraft,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = NetworkEditViewModel(api, mac, initial) as T
    }
}
