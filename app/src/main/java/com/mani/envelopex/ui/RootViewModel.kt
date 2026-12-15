package com.mani.envelopex.ui

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mani.envelopex.R
import com.mani.envelopex.data.auth.GoogleSignInStart
import com.mani.envelopex.data.preferences.UserPreferences
import com.mani.envelopex.data.sync.SyncPhase
import com.mani.envelopex.di.AppContainer
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RootUiState(
    val loading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val hasCycle: Boolean = false,
    val isUnlocked: Boolean = true,
    val authBusy: Boolean = false,
    val gateSyncing: Boolean = false,
    val gatePhase: SyncPhase = SyncPhase.IDLE,
    val accountErrorRes: Int? = null,
)

sealed interface RootEvent {
    data class LaunchAuthorization(val intentSender: IntentSender) : RootEvent
}

private data class AccountGateState(
    val busy: Boolean = false,
    val syncing: Boolean = false,
    val phase: SyncPhase = SyncPhase.IDLE,
    val errorRes: Int? = null,
)

class RootViewModel(private val container: AppContainer) : ViewModel() {

    private val unlocked = MutableStateFlow(false)
    private val accountGate = MutableStateFlow(AccountGateState())

    private val _events = MutableSharedFlow<RootEvent>(extraBufferCapacity = 2)
    val events = _events.asSharedFlow()

    init {
        // Sync on app open (and connectivity return via WorkManager's network constraint).
        container.syncTrigger.requestSync()
    }

    val state: StateFlow<RootUiState> = combine(
        container.preferences.preferences,
        container.repository.observeLatestCycle(),
        unlocked,
        accountGate,
    ) { preferences, cycle, isUnlocked, gate ->
        RootUiState(
            loading = false,
            preferences = preferences,
            hasCycle = cycle != null,
            isUnlocked = isUnlocked || !preferences.appLockEnabled,
            authBusy = gate.busy || gate.syncing,
            gateSyncing = gate.syncing,
            gatePhase = gate.phase,
            accountErrorRes = gate.errorRes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RootUiState(),
    )

    fun continueWithoutAccount() {
        viewModelScope.launch {
            container.preferences.markAccountGateCompleted()
        }
    }

    fun signIn(activity: Activity) {
        val gate = accountGate.value
        if (gate.busy || gate.syncing) return
        viewModelScope.launch {
            accountGate.update { it.copy(busy = true, errorRes = null) }
            when (val result = container.authManager.beginSignIn(activity)) {
                GoogleSignInStart.NotConfigured -> accountGate.update {
                    it.copy(busy = false, errorRes = R.string.account_gate_not_configured_short)
                }
                is GoogleSignInStart.NeedsAuthorization -> {
                    // Stay busy until the consent activity returns a result.
                    _events.emit(RootEvent.LaunchAuthorization(result.intentSender))
                }
                is GoogleSignInStart.Authorized -> finishSignIn()
                is GoogleSignInStart.Failed -> accountGate.update {
                    it.copy(busy = false, errorRes = R.string.account_gate_sign_in_failed)
                }
            }
        }
    }

    fun completeAuthorization(data: Intent?) {
        viewModelScope.launch {
            container.authManager.completeAuthorization(data)
                .onSuccess { finishSignIn() }
                .onFailure {
                    accountGate.update {
                        it.copy(
                            busy = false,
                            syncing = false,
                            errorRes = R.string.account_gate_sign_in_cancelled,
                        )
                    }
                }
        }
    }

    /**
     * Runs the first sync behind the progress screen. Merge is always safe: if both this
     * phone and Drive have records, UUID/updatedAt merge keeps both sides; if this phone
     * is empty and Drive has data, the backup is restored into Room before continuing.
     */
    private suspend fun finishSignIn() {
        accountGate.update {
            it.copy(
                busy = true,
                syncing = true,
                phase = SyncPhase.DOWNLOADING,
                errorRes = null,
            )
        }
        val result = container.syncRepository.sync { phase ->
            accountGate.update { it.copy(phase = phase) }
        }
        accountGate.update {
            it.copy(busy = false, syncing = false, phase = SyncPhase.IDLE)
        }
        if (!result.success && !result.notSignedIn) {
            // Stay signed in, continue into the app with local data, and let WorkManager
            // retry the upload when connectivity allows.
            container.syncTrigger.requestSync()
        }
    }

    fun unlock() {
        unlocked.value = true
    }
}
