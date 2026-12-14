package com.mani.envelopex.ui.screens.pay

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.MonthSnapshot
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class PayPickerUiState(
    val loading: Boolean = true,
    val balances: List<EnvelopeBalance> = emptyList(),
    val snapshot: MonthSnapshot? = null,
)

class PayPickerViewModel(container: AppContainer) : ViewModel() {

    val state: StateFlow<PayPickerUiState> = container.repository.observeCurrentSnapshot()
        .map { snapshot ->
            PayPickerUiState(
                loading = false,
                balances = snapshot?.activeEnvelopeBalances ?: emptyList(),
                snapshot = snapshot,
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = PayPickerUiState(),
        )
}
