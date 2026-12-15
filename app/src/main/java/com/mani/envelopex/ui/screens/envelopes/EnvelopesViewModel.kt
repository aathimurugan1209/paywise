package com.mani.envelopex.ui.screens.envelopes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.MonthSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EnvelopesUiState(
    val loading: Boolean = true,
    val active: List<EnvelopeBalance> = emptyList(),
    val archived: List<Envelope> = emptyList(),
    val snapshot: MonthSnapshot? = null,
)

class EnvelopesViewModel(private val container: AppContainer) : ViewModel() {

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    val state: StateFlow<EnvelopesUiState> = combine(
        container.repository.observeAllEnvelopes(),
        container.repository.observeCurrentSnapshot(),
    ) { envelopes, snapshot ->
        val active = snapshot?.activeEnvelopeBalances ?: envelopes
            .filter { it.isActive }
            .map {
                EnvelopeBalance(
                    envelope = it,
                    allocatedPaise = it.monthlyLimitPaise,
                    spentPaise = 0L,
                    transferredInPaise = 0L,
                    transferredOutPaise = 0L,
                )
            }
        EnvelopesUiState(
            loading = false,
            active = active,
            archived = envelopes.filter { !it.isActive },
            snapshot = snapshot,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = EnvelopesUiState(),
    )

    fun add(
        name: String,
        icon: String,
        colorHex: String,
        limitPaise: Long,
        allocateNow: Long,
        countsTowardDailySpend: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                container.repository.addEnvelope(
                    name = name,
                    icon = icon,
                    colorHex = colorHex,
                    monthlyLimitPaise = limitPaise,
                    initialAllocationPaise = allocateNow,
                    countsTowardDailySpend = countsTowardDailySpend,
                )
            }.onSuccess { _messages.emit(R.string.envelopes_saved) }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    fun update(
        envelopeId: String,
        name: String,
        icon: String,
        colorHex: String,
        limitPaise: Long,
        updateCurrentAllocation: Boolean,
        countsTowardDailySpend: Boolean,
    ) {
        viewModelScope.launch {
            runCatching {
                container.repository.updateEnvelope(
                    envelopeId = envelopeId,
                    name = name,
                    icon = icon,
                    colorHex = colorHex,
                    monthlyLimitPaise = limitPaise,
                    updateCurrentAllocation = updateCurrentAllocation,
                    countsTowardDailySpend = countsTowardDailySpend,
                )
            }.onSuccess { _messages.emit(R.string.envelopes_saved) }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    fun delete(envelopeId: String) {
        viewModelScope.launch {
            runCatching { container.repository.deleteEnvelope(envelopeId) }
                .onSuccess { archived ->
                    _messages.emit(
                        if (archived) R.string.envelopes_archived else R.string.envelopes_deleted
                    )
                }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    fun restore(envelopeId: String) {
        viewModelScope.launch {
            runCatching { container.repository.setEnvelopeActive(envelopeId, true) }
                .onSuccess { _messages.emit(R.string.envelopes_saved) }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    fun move(envelopeId: String, direction: Int) {
        val current = state.value.active.map { it.envelope.id }.toMutableList()
        val index = current.indexOf(envelopeId)
        val target = index + direction
        if (index < 0 || target !in current.indices) return
        val moved = current.removeAt(index)
        current.add(target, moved)
        viewModelScope.launch {
            runCatching { container.repository.reorderEnvelopes(current) }
                .onFailure { _messages.emit(R.string.error_generic) }
        }
    }

    fun allocationFor(envelopeId: String): Long =
        state.value.snapshot?.balanceFor(envelopeId)?.allocatedPaise
            ?: state.value.active.firstOrNull { it.envelope.id == envelopeId }?.allocatedPaise
            ?: 0L
}
