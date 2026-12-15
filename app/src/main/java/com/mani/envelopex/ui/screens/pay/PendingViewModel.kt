package com.mani.envelopex.ui.screens.pay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingUiState(
    val loading: Boolean = true,
    val pending: List<Expense> = emptyList(),
    val envelopes: Map<String, Envelope> = emptyMap(),
)

class PendingViewModel(private val container: AppContainer) : ViewModel() {

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    val state: StateFlow<PendingUiState> = combine(
        container.repository.observePendingExpenses(),
        container.repository.observeAllEnvelopes(),
    ) { pending, envelopes ->
        PendingUiState(
            loading = false,
            pending = pending.sortedByDescending { it.timestamp },
            envelopes = envelopes.associateBy { it.id },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PendingUiState(),
    )

    fun confirm(expenseId: String) = update(expenseId, ExpenseStatus.CONFIRMED, R.string.pay_confirmed)

    fun cancel(expenseId: String) = update(expenseId, ExpenseStatus.CANCELLED, R.string.pay_cancelled)

    private fun update(expenseId: String, status: ExpenseStatus, message: Int) {
        viewModelScope.launch {
            runCatching { container.repository.updateExpenseStatus(expenseId, status) }
                .onSuccess { _messages.emit(message) }
                .onFailure { _messages.emit(R.string.transactions_update_failed) }
        }
    }

    fun delete(expenseId: String) {
        viewModelScope.launch {
            runCatching { container.repository.deleteExpense(expenseId) }
                .onSuccess { _messages.emit(R.string.transactions_deleted) }
                .onFailure { _messages.emit(R.string.transactions_delete_failed) }
        }
    }
}
