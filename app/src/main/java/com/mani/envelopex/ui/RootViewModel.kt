package com.mani.envelopex.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.data.preferences.UserPreferences
import com.mani.envelopex.di.AppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class RootUiState(
    val loading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val hasCycle: Boolean = false,
    val isUnlocked: Boolean = true,
)

class RootViewModel(container: AppContainer) : ViewModel() {

    private val unlocked = MutableStateFlow(false)

    val state: StateFlow<RootUiState> = combine(
        container.preferences.preferences,
        container.repository.observeLatestCycle(),
        unlocked,
    ) { preferences, cycle, isUnlocked ->
        RootUiState(
            loading = false,
            preferences = preferences,
            hasCycle = cycle != null,
            isUnlocked = isUnlocked || !preferences.appLockEnabled,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RootUiState(),
    )

    fun unlock() {
        unlocked.value = true
    }
}
