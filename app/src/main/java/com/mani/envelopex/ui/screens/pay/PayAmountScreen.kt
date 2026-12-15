package com.mani.envelopex.ui.screens.pay

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyKeypad
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.Money

@Composable
fun PayAmountScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: PayAmountViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, handle -> PayAmountViewModel(c, handle) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val haptics = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        viewModel.events.collect {
            onDone()
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        if (state.loading) {
            LoadingState()
        } else if (state.missing) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.pay_invalid_qr),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(onClick = onBack) {
                    Text(stringResource(R.string.pay_scan_again))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                ScreenHeader(
                    title = stringResource(
                        if (state.request?.payeeName != null) {
                            R.string.pay_amount_title
                        } else {
                            R.string.pay_amount_title_generic
                        },
                        state.request?.payeeName ?: stringResource(R.string.pay_payee_unknown),
                    ),
                    onBack = onBack,
                )
                Column(Modifier.padding(horizontal = Spacing.screen)) {
                    PayeeCard(state)
                    Spacer(Modifier.height(16.dp))
                    AmountDisplay(state)
                    Spacer(Modifier.height(8.dp))
                    if (state.fixedAmount) {
                        Text(
                            text = stringResource(R.string.pay_amount_locked),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.manual_balance_after, Money.format(state.balanceAfterPaise)),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.balanceAfterPaise < 0L) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    if (state.request?.payeeAddress != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.pay_upi_id) + ": ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = state.request?.payeeAddress.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                    if (!state.fixedAmount) {
                        MoneyKeypad(
                            onDigit = viewModel::onDigit,
                            onDecimal = viewModel::onDecimal,
                            onBackspace = viewModel::onBackspace,
                            onClear = { viewModel.onAmountChanged("") },
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = viewModel::onNoteChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.common_note)) },
                        placeholder = { Text(stringResource(R.string.placeholder_note)) },
                        maxLines = 2,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    if (state.amountValid && state.balanceAfterPaise < 0L) {
                        InfoCard(
                            title = stringResource(R.string.home_negative_hint),
                            body = stringResource(
                                R.string.pay_negative_warning,
                                state.envelope?.name.orEmpty(),
                                Money.format(state.balanceAfterPaise),
                            ),
                            icon = Icons.Rounded.Payments,
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    if (state.amountValid && state.balanceAfterPaise >= 0L) {
                        InfoCard(
                            title = stringResource(R.string.pay_after_payment),
                            body = Money.format(state.balanceAfterPaise) + " " +
                                stringResource(R.string.common_left) + " · " +
                                stringResource(R.string.pay_selected_envelope) + " " +
                                state.envelope?.name.orEmpty(),
                            icon = Icons.Rounded.Lock,
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                    if (!state.amountValid && state.amountText.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.pay_amount_invalid),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    Button(
                        onClick = viewModel::pay,
                        enabled = state.canPay,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    ) {
                        if (state.launching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.pay_saved_pending))
                        } else {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.pay_pay_button))
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    if (state.showConfirm) {
        ConfirmPaymentDialog(
            amountPaise = state.amountPaise,
            envelopeName = state.envelope?.name.orEmpty(),
            onYes = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                viewModel.confirmPaid()
            },
            onNo = viewModel::markNotPaid,
            onNotSure = viewModel::keepPending,
        )
    }
    if (state.noUpiApp) {
        NoUpiAppDialog(
            onRecordManually = viewModel::recordManually,
            onKeepPending = viewModel::keepPending,
            onDismiss = viewModel::dismissNoUpiApp,
        )
    }
}

@Composable
private fun PayeeCard(state: PayAmountUiState) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.envelope != null) {
                EnvelopeAvatar(state.envelope.icon, state.envelope.colorHex, size = 44.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.pay_selected_envelope),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = state.envelope?.name.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.home_balance_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MoneyText(
                    paise = state.balance?.balancePaise ?: 0L,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

@Composable
private fun AmountDisplay(state: PayAmountUiState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.common_amount),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MoneyText(
            paise = state.amountPaise,
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onSurface,
            animate = false,
        )
    }
}

@Composable
private fun ConfirmPaymentDialog(
    amountPaise: Long,
    envelopeName: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    onNotSure: () -> Unit,
) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 24.dp)
                        .padding(top = 24.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.pay_confirm_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(
                            R.string.pay_confirm_body,
                            Money.format(amountPaise),
                            envelopeName,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = onYes,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.pay_confirm_yes))
                    }
                    OutlinedButton(
                        onClick = onNo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp),
                    ) {
                        Text(stringResource(R.string.pay_confirm_no))
                    }
                    TextButton(
                        onClick = onNotSure,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.pay_confirm_not_sure))
                    }
                }
            }
        }
    }
}

@Composable
private fun NoUpiAppDialog(
    onRecordManually: () -> Unit,
    onKeepPending: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pay_no_upi_app)) },
        text = { Text(stringResource(R.string.pay_upi_blocked)) },
        confirmButton = {
            TextButton(onClick = onRecordManually) {
                Text(stringResource(R.string.pay_manual_fallback))
            }
        },
        dismissButton = {
            TextButton(onClick = onKeepPending) {
                Text(stringResource(R.string.pay_confirm_not_sure))
            }
        },
    )
}
