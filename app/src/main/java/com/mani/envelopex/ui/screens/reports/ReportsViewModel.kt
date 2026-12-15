package com.mani.envelopex.ui.screens.reports

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.MonthCycle
import com.mani.envelopex.domain.model.MonthSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PayeeTotal(val name: String, val totalPaise: Long, val count: Int)

data class ReportsUiState(
    val loading: Boolean = true,
    val cycles: List<MonthCycle> = emptyList(),
    val selected: MonthCycle? = null,
    val snapshot: MonthSnapshot? = null,
    val topPayees: List<PayeeTotal> = emptyList(),
    val exporting: Boolean = false,
)

sealed interface ReportsEvent {
    data class CsvReady(val uri: Uri) : ReportsEvent
    data object CsvError : ReportsEvent
}

class ReportsViewModel(private val container: AppContainer) : ViewModel() {

    private val selectedCycleId = MutableStateFlow<String?>(null)
    private val exporting = MutableStateFlow(false)
    private val _events = MutableSharedFlow<ReportsEvent>(extraBufferCapacity = 1)
    val events = _events.asSharedFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ReportsUiState> = combine(
        container.repository.observeAllCycles(),
        selectedCycleId,
        exporting,
    ) { cycles, selectedId, isExporting ->
        val chosen = cycles.firstOrNull { it.id == selectedId } ?: cycles.firstOrNull()
        Triple(cycles, chosen, isExporting)
    }.flatMapLatest { (cycles, chosen, isExporting) ->
        val snapshotFlow = if (chosen == null) {
            flowOf(null)
        } else {
            container.repository.observeSnapshot(chosen.id)
        }
        snapshotFlow.map { snapshot ->
            val top = snapshot?.confirmedExpenses
                ?.groupBy { expense ->
                    expense.payeeName.ifBlank {
                        expense.note?.takeIf { it.isNotBlank() } ?: "—"
                    }
                }
                ?.map { (name, expenses) ->
                    PayeeTotal(
                        name = name,
                        totalPaise = expenses.sumOf { it.amountPaise },
                        count = expenses.size,
                    )
                }
                ?.sortedByDescending { it.totalPaise }
                ?.take(5)
                .orEmpty()
            ReportsUiState(
                loading = false,
                cycles = cycles,
                selected = chosen,
                snapshot = snapshot,
                topPayees = top,
                exporting = isExporting,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReportsUiState(),
    )

    fun selectCycle(cycleId: String) {
        selectedCycleId.value = cycleId
    }

    fun exportCsv() {
        val snapshot = state.value.snapshot ?: return
        if (exporting.value) return
        viewModelScope.launch {
            exporting.value = true
            runCatching { container.reportExporter.exportMonthCsv(snapshot) }
                .onSuccess { _events.emit(ReportsEvent.CsvReady(it)) }
                .onFailure { _events.emit(ReportsEvent.CsvError) }
            exporting.value = false
        }
    }
}
