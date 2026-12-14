package com.mani.envelopex.ui.screens.manual

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.ui.theme.LocalExtendedColors
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualExpenseScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: ManualExpenseViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, handle -> ManualExpenseViewModel(c, handle) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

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
    LaunchedEffect(state.loading) {
        if (!state.loading && !state.editing) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            ScreenHeader(
                title = stringResource(
                    if (state.editing) R.string.manual_edit_title else R.string.manual_title
                ),
                subtitle = stringResource(
                    if (state.editing) R.string.manual_edit_pending else R.string.manual_quick_hint
                ),
                trailing = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.common_close),
                        )
                    }
                },
            )
            if (state.loading) {
                LoadingState()
            } else {
                Column(Modifier.padding(horizontal = Spacing.screen)) {
                    OutlinedTextField(
                        value = state.amountText,
                        onValueChange = viewModel::onAmountChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                        label = { Text(stringResource(R.string.manual_amount_label)) },
                        prefix = { Text(stringResource(R.string.currency_symbol)) },
                        textStyle = MaterialTheme.typography.headlineMedium,
                        singleLine = true,
                        isError = state.amountText.isNotEmpty() && !state.amountValid,
                        supportingText = {
                            if (state.amountText.isNotEmpty() && !state.amountValid) {
                                Text(stringResource(R.string.manual_amount_required))
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.manual_envelope_label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (state.envelopes.isEmpty()) {
                        InfoCard(
                            title = stringResource(R.string.home_no_envelopes),
                            body = stringResource(R.string.manual_no_envelopes),
                            icon = Icons.Rounded.Payments,
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.envelopes.forEach { balance ->
                                EnvelopeChoiceChip(
                                    balance = balance,
                                    selected = balance.envelope.id == state.selectedEnvelopeId,
                                    onClick = { viewModel.onEnvelopeSelected(balance.envelope.id) },
                                )
                            }
                        }
                    }
                    val selected = state.selectedBalance
                    if (selected != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EnvelopeAvatar(
                                selected.envelope.icon,
                                selected.envelope.colorHex,
                                size = 28.dp,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.manual_selected_envelope,
                                    selected.envelope.name,
                                    Money.format(selected.balancePaise),
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedTextField(
                        value = state.payee,
                        onValueChange = viewModel::onPayeeChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.manual_payee_label)) },
                        placeholder = { Text(stringResource(R.string.manual_payee_placeholder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = viewModel::onNoteChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.manual_note_label)) },
                        placeholder = { Text(stringResource(R.string.manual_note_placeholder)) },
                        maxLines = 3,
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.manual_source),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.source == ExpenseSource.CASH,
                            onClick = { viewModel.onSourceChanged(ExpenseSource.CASH) },
                            label = { Text(stringResource(R.string.manual_cash)) },
                        )
                        FilterChip(
                            selected = state.source == ExpenseSource.MANUAL,
                            onClick = { viewModel.onSourceChanged(ExpenseSource.MANUAL) },
                            label = { Text(stringResource(R.string.manual_manual)) },
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.manual_date_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = DateUtils.dateLabel(state.dateMillis),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    if (!state.dateValid) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.manual_future_date),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (state.amountValid && state.selectedBalance != null &&
                        state.balanceAfterPaise < 0L
                    ) {
                        Spacer(Modifier.height(16.dp))
                        InfoCard(
                            title = stringResource(R.string.home_negative_hint),
                            body = stringResource(
                                R.string.pay_negative_warning,
                                state.selectedBalance!!.envelope.name,
                                Money.format(state.balanceAfterPaise),
                            ),
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            icon = Icons.Rounded.Payments,
                        )
                    }
                    if (state.status == ExpenseStatus.PENDING) {
                        Spacer(Modifier.height(16.dp))
                        InfoCard(
                            title = stringResource(R.string.status_pending),
                            body = stringResource(R.string.manual_pending_note),
                            containerColor = LocalExtendedColors.current.warningContainer,
                            contentColor = LocalExtendedColors.current.onWarningContainer,
                            icon = Icons.Rounded.Payments,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = viewModel::confirmPending) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.manual_confirm_paid))
                            }
                            TextButton(onClick = viewModel::cancelPending) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.manual_mark_unpaid))
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Button(
                        onClick = viewModel::save,
                        enabled = state.canSave,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(
                                if (state.editing) R.string.common_save else R.string.manual_save
                            )
                        )
                    }
                    if (state.editing) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { showDeleteDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                stringResource(R.string.manual_delete_action),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Spacer(Modifier.height(32.dp))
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

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = state.dateMillis,
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.onDateChanged(DateUtils.dateToMillis(date))
                    }
                    showDatePicker = false
                }) {
                    Text(stringResource(R.string.common_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(stringResource(R.string.manual_delete_title)) },
            text = { Text(stringResource(R.string.manual_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete()
                }) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun EnvelopeChoiceChip(
    balance: EnvelopeBalance,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = balance.envelope.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = com.mani.envelopex.ui.components.envelopeIcon(balance.envelope.icon),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
        },
    )
}
