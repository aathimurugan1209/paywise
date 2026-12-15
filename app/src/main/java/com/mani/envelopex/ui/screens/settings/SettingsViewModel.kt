package com.mani.envelopex.ui.screens.settings

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.data.auth.GoogleSignInStart
import com.mani.envelopex.data.preferences.ThemeMode
import com.mani.envelopex.data.preferences.UserPreferences
import com.mani.envelopex.data.sync.SyncStatus
import com.mani.envelopex.di.AppContainer
import com.mani.envelopex.domain.model.RolloverRule
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val versionName: String = "",
    val syncStatus: SyncStatus = SyncStatus(),
    val authBusy: Boolean = false,
)

sealed interface SettingsEvent {
    data class Message(val messageRes: Int) : SettingsEvent
    data class RestoreDone(val envelopes: Int, val expenses: Int, val cycles: Int) : SettingsEvent
    data class LaunchAuthorization(val intentSender: IntentSender) : SettingsEvent
}

class SettingsViewModel(private val container: AppContainer) : ViewModel() {

    private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    private val authBusy = MutableStateFlow(false)

    val state: StateFlow<SettingsUiState> = combine(
        container.preferences.preferences,
        container.syncRepository.status,
        authBusy,
    ) { preferences, syncStatus, busy ->
        SettingsUiState(
            preferences = preferences,
            versionName = versionName(),
            syncStatus = syncStatus.copy(syncing = syncStatus.syncing || busy),
            authBusy = busy,
        )
    }.stateIn(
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

    // ------------------------------------------------------------- account & sync

    fun signIn(activity: Activity) {
        if (authBusy.value || container.syncRepository.status.value.syncing) return
        viewModelScope.launch {
            authBusy.value = true
            when (val result = container.authManager.beginSignIn(activity)) {
                GoogleSignInStart.NotConfigured -> {
                    authBusy.value = false
                    _events.emit(SettingsEvent.Message(R.string.account_gate_not_configured_short))
                }
                is GoogleSignInStart.NeedsAuthorization -> {
                    // Keep busy until the consent activity returns a result.
                    _events.emit(SettingsEvent.LaunchAuthorization(result.intentSender))
                }
                is GoogleSignInStart.Authorized -> runPostSignInSync()
                is GoogleSignInStart.Failed -> {
                    authBusy.value = false
                    _events.emit(SettingsEvent.Message(R.string.account_gate_sign_in_failed))
                }
            }
        }
    }

    fun completeAuthorization(data: Intent?) {
        viewModelScope.launch {
            container.authManager.completeAuthorization(data)
                .onSuccess { runPostSignInSync() }
                .onFailure {
                    authBusy.value = false
                    _events.emit(SettingsEvent.Message(R.string.account_gate_sign_in_cancelled))
                }
        }
    }

    private suspend fun runPostSignInSync() {
        val result = container.syncRepository.sync()
        authBusy.value = false
        if (result.success) {
            _events.emit(SettingsEvent.Message(R.string.settings_account_sync_done))
        } else if (!result.notSignedIn) {
            container.syncTrigger.requestSync()
            _events.emit(SettingsEvent.Message(R.string.settings_account_sync_failed))
        }
    }

    fun syncNow() {
        if (authBusy.value || container.syncRepository.status.value.syncing) return
        viewModelScope.launch {
            if (!container.syncRepository.isSignedIn()) {
                _events.emit(SettingsEvent.Message(R.string.settings_account_sign_in))
                return@launch
            }
            val result = container.syncRepository.sync()
            if (result.success) {
                _events.emit(SettingsEvent.Message(R.string.settings_account_sync_done))
            } else if (!result.notSignedIn) {
                container.syncTrigger.requestSync()
                _events.emit(SettingsEvent.Message(R.string.settings_account_sync_failed))
            }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            container.authManager.signOut()
            _events.emit(SettingsEvent.Message(R.string.settings_account_signed_out))
        }
    }

    // ------------------------------------------------------------- backup & restore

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
