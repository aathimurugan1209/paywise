package com.mani.envelopex.ui.screens.transactions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.util.DateUtils
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionFilters(
    val query: String = "",
    val envelopeId: String? = null,
    val status: ExpenseStatus? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || envelopeId != null || status != null ||
            fromMillis != null || toMillis != null
    val activeCount: Int
        get() = listOf(
            query.isNotBlank(),
            envelopeId != null,
            status != null,
            fromMillis != null || toMillis != null,
        ).count { it }
}

data class TransactionGroup(
    val dayMillis: Long,
    val expenses: List<Expense>,
    val confirmedTotalPaise: Long,
)

data class TransactionsUiState(
    val loading: Boolean = true,
    val snapshot: MonthSnapshot? = null,
    val filters: TransactionFilters = TransactionFilters(),
    val groups: List<TransactionGroup> = emptyList(),
    val totalCount: Int = 0,
    val filteredCount: Int = 0,
    val confirmedTotalPaise: Long = 0L,
    val envelopes: List<Envelope> = emptyList(),
)

class TransactionsViewModel(private val container: AppContainer) : ViewModel() {

    private val filters = MutableStateFlow(TransactionFilters())
    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    val state: StateFlow<TransactionsUiState> = combine(
        container.repository.observeCurrentSnapshot(),
        filters,
    ) { snapshot, currentFilters ->
        if (snapshot == null) {
            TransactionsUiState(loading = false)
        } else {
            val filtered = snapshot.expenses.filter { expense ->
                matches(expense, currentFilters)
            }.sortedByDescending { it.timestamp }
            val groups = filtered
                .groupBy { DateUtils.startOfDayMillis(it.timestamp) }
                .toSortedMap(compareByDescending { it })
                .map { (day, expenses) ->
                    TransactionGroup(
                        dayMillis = day,
                        expenses = expenses,
                        confirmedTotalPaise = expenses
                            .filter { it.status == ExpenseStatus.CONFIRMED }
                            .sumOf { it.amountPaise },
                    )
                }
            TransactionsUiState(
                loading = false,
                snapshot = snapshot,
                filters = currentFilters,
                groups = groups,
                totalCount = snapshot.expenses.size,
                filteredCount = filtered.size,
                confirmedTotalPaise = filtered
                    .filter { it.status == ExpenseStatus.CONFIRMED }
                    .sumOf { it.amountPaise },
                envelopes = snapshot.envelopes,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TransactionsUiState(),
    )

    private fun matches(expense: Expense, filters: TransactionFilters): Boolean {
        if (filters.envelopeId != null && expense.envelopeId != filters.envelopeId) return false
        if (filters.status != null && expense.status != filters.status) return false
        if (filters.fromMillis != null && expense.timestamp < filters.fromMillis) return false
        if (filters.toMillis != null && expense.timestamp > filters.toMillis) return false
        if (filters.query.isNotBlank()) {
            val query = filters.query.trim()
            val haystack = buildString {
                append(expense.payeeName)
                append(' ')
                append(expense.note.orEmpty())
                append(' ')
                append(expense.payeeUpiId.orEmpty())
            }
            if (!haystack.contains(query, ignoreCase = true)) return false
        }
        return true
    }

    fun setQuery(query: String) {
        filters.value = filters.value.copy(query = query)
    }

    fun setEnvelope(envelopeId: String?) {
        filters.value = filters.value.copy(envelopeId = envelopeId)
    }

    fun setStatus(status: ExpenseStatus?) {
        filters.value = filters.value.copy(status = status)
    }

    fun setFromDate(millis: Long?) {
        filters.value = filters.value.copy(
            fromMillis = millis?.let { DateUtils.startOfDayMillis(it) },
        )
    }

    fun setToDate(millis: Long?) {
        filters.value = filters.value.copy(
            toMillis = millis?.let { DateUtils.endOfDayMillis(it) },
        )
    }

    fun clearFilters() {
        filters.value = TransactionFilters()
    }

    fun deleteExpense(expenseId: String) {
        viewModelScope.launch {
            runCatching { container.repository.deleteExpense(expenseId) }
                .onSuccess { _messages.emit(R.string.transactions_deleted) }
                .onFailure { _messages.emit(R.string.transactions_delete_failed) }
        }
    }

    fun setExpenseStatus(expenseId: String, status: ExpenseStatus) {
        viewModelScope.launch {
            runCatching { container.repository.updateExpenseStatus(expenseId, status) }
                .onSuccess {
                    _messages.emit(
                        if (status == ExpenseStatus.CONFIRMED) R.string.pay_confirmed
                        else R.string.pay_cancelled
                    )
                }
                .onFailure { _messages.emit(R.string.transactions_update_failed) }
        }
    }
}
