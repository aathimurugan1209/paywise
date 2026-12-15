package com.mani.envelopex.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.EnvelopeDraft
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class SplitMode { PERCENT, AMOUNT }

data class SplitEntry(
    val key: String,
    val name: String,
    val icon: String,
    val colorHex: String,
    val percent: Int,
    val amountPaise: Long,
)

data class OnboardingUiState(
    val step: Int = 0,
    val salaryText: String = "",
    val salaryPaise: Long = 0L,
    val creditDay: Int = 1,
    val mode: SplitMode = SplitMode.PERCENT,
    val entries: List<SplitEntry> = emptyList(),
    val totalPercent: Int = 0,
    val totalAllocatedPaise: Long = 0L,
    val rolloverRule: RolloverRule = RolloverRule.CARRY,
    val saving: Boolean = false,
    val errorMessage: String? = null,
) {
    val unallocatedPaise: Long get() = salaryPaise - totalAllocatedPaise
    val salaryValid: Boolean get() = salaryPaise > 0L
    val splitValid: Boolean
        get() = salaryValid && totalAllocatedPaise == salaryPaise && entries.all { it.amountPaise >= 0L }
    val canContinue: Boolean
        get() = when (step) {
            0 -> salaryValid
            1 -> splitValid
            else -> splitValid
        }
}

class OnboardingViewModel(private val container: AppContainer) : ViewModel() {

    private val appContext = container.appContext

    private val _state = MutableStateFlow(
        suggestedEntries().let { entries ->
            OnboardingUiState(
                entries = entries,
                totalPercent = entries.sumOf { it.percent },
                totalAllocatedPaise = entries.sumOf { it.amountPaise },
            )
        }
    )
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    private fun suggestedEntries(): List<SplitEntry> {
        fun entry(key: String, nameRes: Int, icon: String, color: String, percent: Int) =
            SplitEntry(
                key = key,
                name = appContext.getString(nameRes),
                icon = icon,
                colorHex = color,
                percent = percent,
                amountPaise = 0L,
            )
        return listOf(
            entry("food", R.string.onboarding_cat_food, "restaurant", "#EF6C4D", 30),
            entry("travel", R.string.onboarding_cat_travel, "flight", "#3F7EA6", 10),
            entry("medical", R.string.onboarding_cat_medical, "medical_services", "#B05A74", 10),
            entry("entertainment", R.string.onboarding_cat_entertainment, "sports_esports", "#7C5CA8", 10),
            entry("rent", R.string.onboarding_cat_rent, "home", "#8A6D3B", 25),
            entry("savings", R.string.onboarding_cat_savings, "savings", "#0E7C66", 15),
            entry("others", R.string.onboarding_cat_others, "category", "#6B7280", 0),
        )
    }

    fun onSalaryChanged(raw: String) {
        val sanitized = Money.sanitizeInput(raw)
        val salary = Money.parseToPaise(sanitized) ?: 0L
        updateState { current ->
            val entries = if (current.mode == SplitMode.PERCENT) {
                deriveAmounts(current.entries, salary)
            } else {
                current.entries.map {
                    it.copy(percent = percentFor(it.amountPaise, salary))
                }
            }
            current.copy(
                salaryText = sanitized,
                salaryPaise = salary,
                entries = entries,
                totalPercent = entries.sumOf { it.percent },
                totalAllocatedPaise = entries.sumOf { it.amountPaise },
            )
        }
    }

    fun onCreditDayChanged(day: Int) {
        updateState { it.copy(creditDay = day.coerceIn(1, 31)) }
    }

    fun onModeChanged(mode: SplitMode) {
        updateState { current ->
            val entries = when (mode) {
                SplitMode.PERCENT -> {
                    val normalized = normalizePercents(current.entries, current.salaryPaise)
                    deriveAmounts(normalized, current.salaryPaise)
                }
                SplitMode.AMOUNT -> current.entries.map {
                    it.copy(percent = percentFor(it.amountPaise, current.salaryPaise))
                }
            }
            current.copy(
                mode = mode,
                entries = entries,
                totalPercent = entries.sumOf { it.percent },
                totalAllocatedPaise = entries.sumOf { it.amountPaise },
            )
        }
    }

    fun onPercentChanged(key: String, percent: Int) {
        updateState { current ->
            val entries = current.entries.map {
                if (it.key == key) it.copy(percent = percent.coerceIn(0, 100)) else it
            }
            val withAmounts = if (current.mode == SplitMode.PERCENT) {
                deriveAmounts(entries, current.salaryPaise)
            } else {
                entries
            }
            current.copy(
                entries = withAmounts,
                totalPercent = withAmounts.sumOf { it.percent },
                totalAllocatedPaise = withAmounts.sumOf { it.amountPaise },
            )
        }
    }

    fun onAmountChanged(key: String, amountPaise: Long) {
        updateState { current ->
            val entries = current.entries.map {
                if (it.key == key) {
                    it.copy(
                        amountPaise = amountPaise.coerceAtLeast(0L),
                        percent = percentFor(amountPaise, current.salaryPaise),
                    )
                } else {
                    it
                }
            }
            current.copy(
                entries = entries,
                totalPercent = entries.sumOf { it.percent },
                totalAllocatedPaise = entries.sumOf { it.amountPaise },
            )
        }
    }

    fun onRolloverRuleChanged(rule: RolloverRule) {
        updateState { it.copy(rolloverRule = rule) }
    }

    fun nextStep() {
        updateState { current ->
            if (current.step < 2 && current.canContinue) current.copy(step = current.step + 1) else current
        }
    }

    fun previousStep() {
        updateState { current -> current.copy(step = (current.step - 1).coerceAtLeast(0)) }
    }

    fun resetSuggestedSplit() {
        updateState { current ->
            val entries = deriveAmounts(suggestedEntries(), current.salaryPaise)
            current.copy(
                mode = SplitMode.PERCENT,
                entries = entries,
                totalPercent = entries.sumOf { it.percent },
                totalAllocatedPaise = entries.sumOf { it.amountPaise },
            )
        }
    }

    fun clearError() {
        updateState { it.copy(errorMessage = null) }
    }

    fun startBudgeting() {
        val current = _state.value
        if (current.saving || !current.splitValid) return
        _state.value = current.copy(saving = true, errorMessage = null)
        viewModelScope.launch {
            runCatching {
                container.repository.createInitialMonth(
                    salaryPaise = current.salaryPaise,
                    creditDay = current.creditDay,
                    yearMonth = DateUtils.yearMonthKey(),
                    drafts = current.entries.map {
                        EnvelopeDraft(
                            name = it.name,
                            icon = it.icon,
                            colorHex = it.colorHex,
                            allocationPaise = it.amountPaise,
                            countsTowardDailySpend = it.key != "savings" && it.key != "rent",
                        )
                    },
                    rolloverRule = current.rolloverRule,
                )
                container.preferences.setCreditDay(current.creditDay)
                container.preferences.setRolloverRule(current.rolloverRule)
            }.onFailure {
                _state.value = _state.value.copy(
                    saving = false,
                    errorMessage = appContext.getString(R.string.error_generic),
                )
            }
        }
    }

    private fun updateState(transform: (OnboardingUiState) -> OnboardingUiState) {
        _state.value = transform(_state.value)
    }

    private fun deriveAmounts(entries: List<SplitEntry>, salary: Long): List<SplitEntry> {
        if (salary <= 0L) return entries.map { it.copy(amountPaise = 0L) }
        val totalPercent = entries.sumOf { it.percent }
        val raw = entries.map { salary * it.percent / 100L }
        val adjusted = raw.toMutableList()
        if (totalPercent == 100) {
            val remainder = salary - raw.sum()
            if (remainder != 0L) {
                val targetIndex = entries.indices.maxByOrNull { entries[it].percent } ?: 0
                adjusted[targetIndex] = (adjusted[targetIndex] + remainder).coerceAtLeast(0L)
            }
        }
        return entries.mapIndexed { index, entry -> entry.copy(amountPaise = adjusted[index]) }
    }

    private fun normalizePercents(entries: List<SplitEntry>, salary: Long): List<SplitEntry> {
        if (salary <= 0L) return entries
        val percents = entries.map { percentFor(it.amountPaise, salary) }.toMutableList()
        val difference = 100 - percents.sum()
        if (difference != 0 && entries.sumOf { it.amountPaise } == salary) {
            val targetIndex = entries.indices.maxByOrNull { entries[it].amountPaise } ?: 0
            percents[targetIndex] = (percents[targetIndex] + difference).coerceIn(0, 100)
        }
        return entries.mapIndexed { index, entry -> entry.copy(percent = percents[index]) }
    }

    private fun percentFor(amount: Long, salary: Long): Int {
        if (salary <= 0L) return 0
        return ((amount.toDouble() * 100.0) / salary.toDouble()).toInt().coerceIn(0, 100)
    }
}
