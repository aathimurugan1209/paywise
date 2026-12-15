package com.mani.envelopex.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.navigation.EnvelopeXNavHost
import com.mani.envelopex.ui.screens.account.AccountGateScreen
import com.mani.envelopex.ui.screens.account.SyncProgressScreen
import com.mani.envelopex.ui.screens.lock.LockScreen
import com.mani.envelopex.ui.screens.onboarding.OnboardingScreen
import com.mani.envelopex.ui.theme.EnvelopeXTheme
import com.mani.envelopex.util.findActivity

@Composable
fun EnvelopeXRoot() {
    val container = LocalAppContainer.current
    val viewModel: RootViewModel = viewModel(
        factory = AppViewModelFactory(container) { appContainer, _ -> RootViewModel(appContainer) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val authorizationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.completeAuthorization(result.data)
    }
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is RootEvent.LaunchAuthorization -> {
                    runCatching {
                        authorizationLauncher.launch(
                            IntentSenderRequest.Builder(event.intentSender).build()
                        )
                    }.onFailure {
                        // Nothing could be launched; surface it as a cancelled authorization
                        // so the busy state clears instead of locking the sign-in button.
                        viewModel.completeAuthorization(null)
                    }
                }
            }
        }
    }

    EnvelopeXTheme(
        themeMode = state.preferences.themeMode,
        dynamicColor = state.preferences.dynamicColor,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when {
                state.loading -> AppLoading()
                state.gateSyncing -> SyncProgressScreen(state.gatePhase)
                !state.preferences.accountGateCompleted -> AccountGateScreen(
                    authBusy = state.authBusy,
                    errorMessageRes = state.accountErrorRes,
                    configured = container.authManager.isConfigured,
                    onSignIn = { context.findActivity()?.let(viewModel::signIn) },
                    onContinueWithoutAccount = viewModel::continueWithoutAccount,
                )
                !state.hasCycle -> OnboardingScreen()
                !state.isUnlocked -> LockScreen(onUnlocked = viewModel::unlock)
                else -> EnvelopeXNavHost()
            }
        }
    }
}

@Composable
private fun AppLoading() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.common_loading),
            style = MaterialTheme.typography.bodyMedium,
        )
        LoadingState(Modifier.align(Alignment.BottomCenter))
    }
}
