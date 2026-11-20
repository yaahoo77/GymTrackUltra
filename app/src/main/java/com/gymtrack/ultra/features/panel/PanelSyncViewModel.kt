package com.gymtrack.ultra.features.panel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import com.gymtrack.ultra.core.panel.PanelStatus
import com.gymtrack.ultra.core.panel.PanelStore
import com.gymtrack.ultra.core.panel.PanelSyncScheduler
import com.gymtrack.ultra.core.panel.PanelToken
import com.gymtrack.ultra.core.panel.PanelUrl
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PanelSyncUiState(
    val isLoading: Boolean = true,
    val status: PanelStatus = PanelStatus(),
    /** Zadanie WorkManagera: czeka na sieć / trwa wysyłka. */
    val work: WorkInfo.State? = null,
)

@HiltViewModel
class PanelSyncViewModel @Inject constructor(
    private val store: PanelStore,
    private val scheduler: PanelSyncScheduler,
) : ViewModel() {

    val uiState: StateFlow<PanelSyncUiState> = combine(store.status, scheduler.observeState()) { status, work ->
        PanelSyncUiState(isLoading = false, status = status, work = work)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PanelSyncUiState())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** Zapisuje adres i (jeśli wpisany) token, potem od razu wysyła. Pusty token = zostaw zapisany. */
    fun save(urlInput: String, tokenInput: String) {
        viewModelScope.launch {
            val base = PanelUrl.normalize(urlInput)
            if (base == null) {
                _messages.send("Wpisz adres Panelu zaczynający się od https://")
                return@launch
            }
            val hasStored = uiState.value.status.hasToken
            val token = if (tokenInput.isBlank()) null else PanelToken.normalize(tokenInput)
            if (tokenInput.isNotBlank() && token == null) {
                _messages.send("To nie wygląda na token z Panelu (zaczyna się od pk_).")
                return@launch
            }
            if (token == null && !hasStored) {
                _messages.send("Wklej token urządzenia z Panelu.")
                return@launch
            }
            runCatching { store.save(base, token) }
                .onSuccess {
                    scheduler.sendNow()
                    _messages.send("Zapisano. Wysyłamy pierwsze podsumowanie…")
                }
                .onFailure { _messages.send("Nie udało się zapisać połączenia.") }
        }
    }

    fun sendNow() {
        if (!uiState.value.status.isConfigured) return
        scheduler.sendNow()
    }

    fun disconnect() {
        viewModelScope.launch {
            scheduler.cancel()
            store.clear()
            _messages.send("Odłączono. Nic więcej nie zostanie wysłane.")
        }
    }
}
