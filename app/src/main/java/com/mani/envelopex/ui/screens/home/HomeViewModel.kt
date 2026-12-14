package com.mani.envelopex.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.DashboardSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val loading: Boolean = true,
    val summary: DashboardSummary? = null,
    val pendingCount: Int = 0,
    val error: Boolean = false,
)

class HomeViewModel(container: AppContainer) : ViewModel() {

    val state: StateFlow<HomeUiState> = combine(
        container.repository.observeDashboard(),
        container.repository.observePendingExpenses(),
    ) { dashboard, pending ->
        HomeUiState(
            loading = false,
            summary = dashboard,
            pendingCount = pending.size,
            error = dashboard == null,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )
}
