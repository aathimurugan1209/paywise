package com.mani.envelopex.ui.screens.manual

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

data class ManualExpenseUiState(
    val loading: Boolean = true,
    val editing: Boolean = false,
    val editingExpenseId: String? = null,
    val amountText: String = "",
    val selectedEnvelopeId: String? = null,
    val note: String = "",
    val payee: String = "",
    val dateMillis: Long = System.currentTimeMillis(),
    val source: ExpenseSource = ExpenseSource.MANUAL,
    val status: ExpenseStatus = ExpenseStatus.CONFIRMED,
    val snapshot: MonthSnapshot? = null,
    val envelopes: List<EnvelopeBalance> = emptyList(),
    val selectedBalance: EnvelopeBalance? = null,
    val saving: Boolean = false,
    val errorMessage: String? = null,
) {
    val amountPaise: Long get() = Money.parseToPaise(amountText) ?: 0L
    val amountValid: Boolean get() = amountPaise > 0L
    val envelopeValid: Boolean get() = selectedEnvelopeId != null
    val dateValid: Boolean get() = !DateUtils.millisToLocalDate(dateMillis).isAfter(LocalDate.now())
    val canSave: Boolean get() = amountValid && envelopeValid && dateValid && !saving
    val balanceAfterPaise: Long
        get() {
            val current = selectedBalance?.balancePaise ?: 0L
            if (!editing || status != ExpenseStatus.CONFIRMED) return current - amountPaise
            return current - amountPaise
        }
}

sealed interface ManualEvent {
    data object Saved : ManualEvent
    data object Deleted : ManualEvent
}

class ManualExpenseViewModel(
    private val container: AppContainer,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val expenseId: String = savedStateHandle.get<String>("expenseId").orEmpty()
    private val _state = MutableStateFlow(ManualExpenseUiState())
    val state: StateFlow<ManualExpenseUiState> = _state
    private val _events = MutableSharedFlow<ManualEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val snapshot = container.repository.getCurrentSnapshot()
            val existing = if (expenseId.isNotBlank()) container.repository.getExpense(expenseId) else null
            val balances = snapshot?.envelopeBalances?.filter { it.envelope.isActive } ?: emptyList()
            val selectedId = existing?.envelopeId
                ?: balances.firstOrNull()?.envelope?.id
            _state.value = ManualExpenseUiState(
                loading = false,
                editing = existing != null,
                editingExpenseId = existing?.id,
                amountText = existing?.let { Money.toPlainDecimal(it.amountPaise) } ?: "",
                selectedEnvelopeId = selectedId,
                note = existing?.note.orEmpty(),
                payee = existing?.payeeName.orEmpty(),
                dateMillis = existing?.timestamp ?: System.currentTimeMillis(),
                source = existing?.source ?: ExpenseSource.MANUAL,
                status = existing?.status ?: ExpenseStatus.CONFIRMED,
                snapshot = snapshot,
                envelopes = balances,
                selectedBalance = balances.firstOrNull { it.envelope.id == selectedId },
            )
        }
    }

    fun onAmountChanged(raw: String) {
        _state.value = _state.value.copy(amountText = Money.sanitizeInput(raw))
    }

    fun onEnvelopeSelected(envelopeId: String) {
        val balance = _state.value.envelopes.firstOrNull { it.envelope.id == envelopeId }
        _state.value = _state.value.copy(
            selectedEnvelopeId = envelopeId,
            selectedBalance = balance,
        )
    }

    fun onNoteChanged(note: String) {
        _state.value = _state.value.copy(note = note.take(200))
    }

    fun onPayeeChanged(payee: String) {
        _state.value = _state.value.copy(payee = payee.take(80))
    }

    fun onDateChanged(millis: Long) {
        _state.value = _state.value.copy(dateMillis = millis)
    }

    fun onSourceChanged(source: ExpenseSource) {
        if (source == ExpenseSource.QR_UPI) return
        _state.value = _state.value.copy(source = source)
    }

    fun save() {
        val current = _state.value
        if (!current.canSave) return
        val envelopeId = current.selectedEnvelopeId ?: return
        val cycleId = current.snapshot?.cycle?.id
        if (current.editing) {
            viewModelScope.launch {
                _state.value = current.copy(saving = true, errorMessage = null)
                val existing = container.repository.getExpense(current.editingExpenseId.orEmpty())
                if (existing == null) {
                    _state.value = _state.value.copy(
                        saving = false,
                        errorMessage = container.appContext.getString(R.string.manual_error_save),
                    )
                    return@launch
                }
                runCatching {
                    container.repository.updateExpense(
                        existing.copy(
                            envelopeId = envelopeId,
                            amountPaise = current.amountPaise,
                            payeeName = current.payee.trim(),
                            note = current.note.trim().ifBlank { null },
                            timestamp = current.dateMillis,
                            source = current.source,
                        )
                    )
                }.onSuccess {
                    _events.emit(ManualEvent.Saved)
                }.onFailure {
                    _state.value = _state.value.copy(
                        saving = false,
                        errorMessage = container.appContext.getString(R.string.manual_error_save),
                    )
                }
            }
        } else {
            if (cycleId == null) {
                _state.value = current.copy(errorMessage = container.appContext.getString(R.string.error_no_cycle))
                return
            }
            viewModelScope.launch {
                _state.value = current.copy(saving = true, errorMessage = null)
                runCatching {
                    container.repository.addExpense(
                        envelopeId = envelopeId,
                        monthCycleId = cycleId,
                        amountPaise = current.amountPaise,
                        payeeName = current.payee.trim(),
                        payeeUpiId = null,
                        note = current.note.trim().ifBlank { null },
                        timestamp = current.dateMillis,
                        status = ExpenseStatus.CONFIRMED,
                        source = current.source,
                    )
                }.onSuccess {
                    _events.emit(ManualEvent.Saved)
                }.onFailure {
                    _state.value = _state.value.copy(
                        saving = false,
                        errorMessage = container.appContext.getString(R.string.manual_error_save),
                    )
                }
            }
        }
    }

    fun confirmPending() {
        val id = _state.value.editingExpenseId ?: return
        viewModelScope.launch {
            runCatching {
                container.repository.updateExpenseStatus(id, ExpenseStatus.CONFIRMED)
            }.onSuccess {
                _events.emit(ManualEvent.Saved)
            }.onFailure {
                _state.value = _state.value.copy(
                    errorMessage = container.appContext.getString(R.string.transactions_update_failed),
                )
            }
        }
    }

    fun cancelPending() {
        val id = _state.value.editingExpenseId ?: return
        viewModelScope.launch {
            runCatching {
                container.repository.updateExpenseStatus(id, ExpenseStatus.CANCELLED)
            }.onSuccess {
                _events.emit(ManualEvent.Saved)
            }.onFailure {
                _state.value = _state.value.copy(
                    errorMessage = container.appContext.getString(R.string.transactions_update_failed),
                )
            }
        }
    }

    fun delete() {
        val id = _state.value.editingExpenseId ?: return
        viewModelScope.launch {
            runCatching { container.repository.deleteExpense(id) }
                .onSuccess { _events.emit(ManualEvent.Deleted) }
                .onFailure {
                    _state.value = _state.value.copy(
                        errorMessage = container.appContext.getString(R.string.manual_error_delete),
                    )
                }
        }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }
}
