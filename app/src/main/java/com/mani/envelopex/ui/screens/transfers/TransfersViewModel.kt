package com.mani.envelopex.ui.screens.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.Transfer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransfersUiState(
    val loading: Boolean = true,
    val balances: List<EnvelopeBalance> = emptyList(),
    val transfers: List<Transfer> = emptyList(),
    val envelopes: Map<String, Envelope> = emptyMap(),
    val cycleId: String? = null,
)

class TransfersViewModel(private val container: AppContainer) : ViewModel() {

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    val state: StateFlow<TransfersUiState> = container.repository.observeCurrentSnapshot()
        .map { snapshot ->
            TransfersUiState(
                loading = false,
                balances = snapshot?.activeEnvelopeBalances ?: emptyList(),
                transfers = snapshot?.transfers?.sortedByDescending { it.timestamp } ?: emptyList(),
                envelopes = snapshot?.envelopes?.associateBy { it.id } ?: emptyMap(),
                cycleId = snapshot?.cycle?.id,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TransfersUiState(),
        )

    fun move(fromId: String?, toId: String?, amountPaise: Long) {
        val cycleId = state.value.cycleId
        when {
            fromId == null || toId == null || fromId == toId ->
                emitMessage(R.string.transfers_same_envelope)
            cycleId == null -> emitMessage(R.string.error_no_cycle)
            amountPaise <= 0L -> emitMessage(R.string.transfers_invalid_amount)
            else -> viewModelScope.launch {
                runCatching {
                    container.repository.moveMoney(
                        fromEnvelopeId = fromId,
                        toEnvelopeId = toId,
                        monthCycleId = cycleId,
                        amountPaise = amountPaise,
                    )
                }.onSuccess { _messages.emit(R.string.transfers_saved) }
                    .onFailure { _messages.emit(R.string.error_generic) }
            }
        }
    }

    fun deleteTransfer(transferId: String) {
        viewModelScope.launch {
            runCatching { container.repository.deleteTransfer(transferId) }
                .onSuccess { _messages.emit(R.string.transfers_deleted) }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    private fun emitMessage(message: Int) {
        viewModelScope.launch { _messages.emit(message) }
    }
}
