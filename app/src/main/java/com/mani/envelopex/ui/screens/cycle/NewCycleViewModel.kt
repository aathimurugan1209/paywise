package com.mani.envelopex.ui.screens.cycle

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.util.Money
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class CycleEntry(
    val envelope: Envelope,
    val percent: Int,
    val amountPaise: Long,
)

data class NewCycleUiState(
    val loading: Boolean = true,
    val snapshot: MonthSnapshot? = null,
    val salaryText: String = "",
    val salaryPaise: Long = 0L,
    val creditDay: Int = 1,
    val rule: RolloverRule = RolloverRule.CARRY,
    val entries: List<CycleEntry> = emptyList(),
    val starting: Boolean = false,
    val errorMessage: String? = null,
) {
    val totalPercent: Int get() = entries.sumOf { it.percent }
    val totalAllocatedPaise: Long get() = entries.sumOf { it.amountPaise }
    val salaryValid: Boolean get() = salaryPaise > 0L
    val canStart: Boolean
        get() = salaryValid && totalPercent == 100 && entries.all { it.amountPaise >= 0L } && !starting
}

sealed interface CycleEvent {
    data object Started : CycleEvent
}

class NewCycleViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(NewCycleUiState())
    val state: StateFlow<NewCycleUiState> = _state
    private val _events = MutableSharedFlow<CycleEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            val snapshot = container.repository.getCurrentSnapshot()
            val prefs = container.preferences.preferences.first()
            val salary = snapshot?.cycle?.salaryAmountPaise ?: 0L
            val salaryText = if (salary > 0L) Money.toPlainDecimal(salary) else ""
            val base = snapshot?.activeEnvelopeBalances.orEmpty().map { balance ->
                val percent = if (salary > 0L) {
                    Money.percent(balance.allocatedPaise, salary).coerceIn(0, 100)
                } else {
                    0
                }
                CycleEntry(
                    envelope = balance.envelope,
                    percent = percent,
                    amountPaise = salary * percent / 100L,
                )
            }
            _state.value = NewCycleUiState(
                loading = false,
                snapshot = snapshot,
                salaryText = salaryText,
                salaryPaise = salary,
                creditDay = prefs.creditDay,
                rule = prefs.rolloverRule,
                entries = base,
            )
        }
    }

    fun onSalaryChanged(raw: String) {
        val text = Money.sanitizeInput(raw)
        val salary = Money.parseToPaise(text) ?: 0L
        _state.value = _state.value.copy(
            salaryText = text,
            salaryPaise = salary,
            entries = deriveAmounts(_state.value.entries, salary),
        )
    }

    fun onPercentChanged(envelopeId: String, percent: Int) {
        val current = _state.value
        val entries = current.entries.map {
            if (it.envelope.id == envelopeId) it.copy(percent = percent.coerceIn(0, 100)) else it
        }
        _state.value = current.copy(
            entries = deriveAmounts(entries, current.salaryPaise),
        )
    }

    fun onRuleChanged(rule: RolloverRule) {
        _state.value = _state.value.copy(rule = rule)
    }

    fun onCreditDayChanged(day: Int) {
        _state.value = _state.value.copy(creditDay = day.coerceIn(1, 31))
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    fun start() {
        val current = _state.value
        if (!current.canStart) return
        _state.value = current.copy(starting = true, errorMessage = null)
        viewModelScope.launch {
            runCatching {
                container.repository.startNewMonth(
                    salaryPaise = current.salaryPaise,
                    creditDay = current.creditDay,
                    baseAllocations = current.entries.associate {
                        it.envelope.id to it.amountPaise
                    },
                    rolloverRule = current.rule,
                )
                container.preferences.setCreditDay(current.creditDay)
                container.preferences.setRolloverRule(current.rule)
            }.onSuccess {
                _events.emit(CycleEvent.Started)
            }.onFailure {
                _state.value = _state.value.copy(
                    starting = false,
                    errorMessage = container.appContext.getString(R.string.error_generic),
                )
            }
        }
    }

    private fun deriveAmounts(entries: List<CycleEntry>, salary: Long): List<CycleEntry> {
        if (salary <= 0L) return entries.map { it.copy(amountPaise = 0L) }
        val raw = entries.map { salary * it.percent / 100L }
        val adjusted = raw.toMutableList()
        if (entries.sumOf { it.percent } == 100) {
            val remainder = salary - raw.sum()
            if (remainder != 0L) {
                val index = entries.indices.maxByOrNull { entries[it].percent } ?: 0
                adjusted[index] = (adjusted[index] + remainder).coerceAtLeast(0L)
            }
        }
        return entries.mapIndexed { index, entry ->
            entry.copy(amountPaise = adjusted[index])
        }
    }
}
