package com.mani.envelopex.ui.screens.pay

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.util.Money
import com.mani.envelopex.util.UpiLauncher
import com.mani.envelopex.util.UpiParseResult
import com.mani.envelopex.util.UpiParser
import com.mani.envelopex.util.UpiPaymentRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

data class PayAmountUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val envelope: Envelope? = null,
    val balance: EnvelopeBalance? = null,
    val request: UpiPaymentRequest? = null,
    val amountText: String = "",
    val note: String = "",
    val launching: Boolean = false,
    val showConfirm: Boolean = false,
    val noUpiApp: Boolean = false,
    val errorMessage: String? = null,
) {
    val fixedAmount: Boolean get() = request?.hasFixedAmount == true
    val amountPaise: Long get() = Money.parseToPaise(amountText) ?: 0L
    val amountValid: Boolean get() = amountPaise > 0L
    val balanceAfterPaise: Long get() = (balance?.balancePaise ?: 0L) - amountPaise
    val canPay: Boolean get() = amountValid && envelope != null && !launching
}

sealed interface PayEvent {
    data object Finished : PayEvent
}

class PayAmountViewModel(
    private val container: AppContainer,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val envelopeId: String = savedStateHandle.get<String>("envelopeId").orEmpty()
    private val rawQr: String = savedStateHandle.get<String>("qr").orEmpty()

    private val _state = MutableStateFlow(PayAmountUiState())
    val state: StateFlow<PayAmountUiState> = _state
    private val _events = MutableSharedFlow<PayEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    private var pendingExpenseId: String? = null
    private var snapshot: MonthSnapshot? = null

    init {
        viewModelScope.launch {
            val current = container.repository.getCurrentSnapshot()
            snapshot = current
            val envelope = current?.envelopes?.firstOrNull { it.id == envelopeId }
            val balance = current?.balanceFor(envelopeId)
            val request = (UpiParser.parse(rawQr) as? UpiParseResult.Success)?.request
            if (envelope == null || request == null) {
                _state.value = PayAmountUiState(loading = false, missing = true)
                return@launch
            }
            _state.value = PayAmountUiState(
                loading = false,
                envelope = envelope,
                balance = balance,
                request = request,
                amountText = request.amountPaise?.let { Money.toPlainDecimal(it) }.orEmpty(),
                note = request.transactionNote.orEmpty(),
            )
        }
    }

    fun onAmountChanged(raw: String) {
        if (_state.value.fixedAmount) return
        _state.value = _state.value.copy(amountText = Money.sanitizeInput(raw))
    }

    fun onDigit(digit: Char) {
        if (_state.value.fixedAmount) return
        onAmountChanged(_state.value.amountText + digit)
    }

    fun onDecimal() {
        if (_state.value.fixedAmount) return
        val current = _state.value.amountText
        if (!current.contains('.')) {
            onAmountChanged(if (current.isEmpty()) "0." else "$current.")
        }
    }

    fun onBackspace() {
        if (_state.value.fixedAmount) return
        val current = _state.value.amountText
        if (current.isNotEmpty()) onAmountChanged(current.dropLast(1))
    }

    fun onNoteChanged(note: String) {
        _state.value = _state.value.copy(note = note.take(120))
    }

    fun pay() {
        val current = _state.value
        val request = current.request ?: return
        val cycle = snapshot?.cycle
        if (!current.canPay || cycle == null) return
        _state.value = current.copy(launching = true, errorMessage = null)
        viewModelScope.launch {
            val note = current.note.trim().ifBlank {
                request.transactionNote ?: container.appContext.getString(R.string.pay_note_default)
            }
            val id = runCatching {
                container.repository.createPendingPayment(
                    envelopeId = envelopeId,
                    monthCycleId = cycle.id,
                    amountPaise = current.amountPaise,
                    payeeName = request.payeeName
                        ?: container.appContext.getString(R.string.pay_payee_unknown),
                    payeeUpiId = request.payeeAddress,
                    note = note,
                )
            }.getOrElse {
                _state.value = _state.value.copy(
                    launching = false,
                    errorMessage = container.appContext.getString(R.string.error_generic),
                )
                return@launch
            }
            pendingExpenseId = id
            val uri = UpiParser.buildPayUri(
                payeeAddress = request.payeeAddress,
                payeeName = request.payeeName,
                amountPaise = current.amountPaise,
                note = note,
                merchantCode = request.merchantCode,
                transactionRef = request.transactionRef,
            )
            val launched = UpiLauncher.launch(
                context = container.appContext,
                uri = uri,
                chooserTitle = container.appContext.getString(R.string.pay_choose_app),
            )
            _state.value = _state.value.copy(
                launching = false,
                showConfirm = launched,
                noUpiApp = !launched,
            )
        }
    }

    fun confirmPaid() {
        val id = pendingExpenseId ?: return
        viewModelScope.launch {
            runCatching { container.repository.updateExpenseStatus(id, ExpenseStatus.CONFIRMED) }
                .onSuccess { _events.emit(PayEvent.Finished) }
                .onFailure {
                    _state.value = _state.value.copy(
                        errorMessage = container.appContext.getString(R.string.error_generic),
                    )
                }
        }
    }

    fun markNotPaid() {
        val id = pendingExpenseId ?: return
        viewModelScope.launch {
            runCatching { container.repository.updateExpenseStatus(id, ExpenseStatus.CANCELLED) }
                .onSuccess { _events.emit(PayEvent.Finished) }
                .onFailure {
                    _state.value = _state.value.copy(
                        errorMessage = container.appContext.getString(R.string.error_generic),
                    )
                }
        }
    }

    fun keepPending() {
        viewModelScope.launch { _events.emit(PayEvent.Finished) }
    }

    fun recordManually() {
        val id = pendingExpenseId ?: return
        viewModelScope.launch {
            runCatching { container.repository.markPendingAsManuallyPaid(id) }
                .onSuccess { _events.emit(PayEvent.Finished) }
                .onFailure {
                    _state.value = _state.value.copy(
                        errorMessage = container.appContext.getString(R.string.error_generic),
                    )
                }
        }
    }

    fun dismissNoUpiApp() {
        _state.value = _state.value.copy(noUpiApp = false)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }
}
