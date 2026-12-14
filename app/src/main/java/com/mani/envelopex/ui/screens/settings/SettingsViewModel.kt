package com.mani.envelopex.ui.screens.settings

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.data.preferences.ThemeMode
import com.mani.envelopex.data.preferences.UserPreferences
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.RolloverRule
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val versionName: String = "",
)

sealed interface SettingsEvent {
    data class Message(val messageRes: Int) : SettingsEvent
    data class RestoreDone(val envelopes: Int, val expenses: Int, val cycles: Int) : SettingsEvent
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    val state: StateFlow<SettingsUiState> = container.preferences.preferences
        .map { preferences ->
            SettingsUiState(
                preferences = preferences,
                versionName = versionName(),
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SettingsUiState(versionName = versionName()),
        )

    private fun versionName(): String = runCatching {
        container.appContext.packageManager
            .getPackageInfo(container.appContext.packageName, 0)
            .versionName
    }.getOrNull().orEmpty()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { container.preferences.setThemeMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { container.preferences.setDynamicColor(enabled) }
    }

    fun setRolloverRule(rule: RolloverRule) {
        viewModelScope.launch { container.preferences.setRolloverRule(rule) }
    }

    fun setAppLock(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.setAppLockEnabled(enabled)
            _events.emit(
                SettingsEvent.Message(
                    if (enabled) R.string.settings_app_lock_enabled
                    else R.string.settings_app_lock_disabled
                )
            )
        }
    }

    fun backup(uri: Uri) {
        viewModelScope.launch {
            container.backupManager.exportTo(uri)
                .onSuccess { _events.emit(SettingsEvent.Message(R.string.settings_backup_done)) }
                .onFailure { _events.emit(SettingsEvent.Message(R.string.settings_backup_error)) }
        }
    }

    fun restore(uri: Uri) {
        viewModelScope.launch {
            container.backupManager.restoreFrom(uri)
                .onSuccess { stats ->
                    _events.emit(
                        SettingsEvent.RestoreDone(
                            envelopes = stats.envelopes,
                            expenses = stats.expenses,
                            cycles = stats.cycles,
                        )
                    )
                }
                .onFailure { _events.emit(SettingsEvent.Message(R.string.settings_restore_error)) }
        }
    }

    fun deleteAll() {
        viewModelScope.launch {
            runCatching { container.repository.deleteAllData() }
                .onSuccess { _events.emit(SettingsEvent.Message(R.string.settings_deleted)) }
                .onFailure { _events.emit(SettingsEvent.Message(R.string.error_generic)) }
        }
    }
}
