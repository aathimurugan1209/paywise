package com.mani.envelopex.ui.screens.transactions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.TransactionRow
import com.mani.envelopex.ui.components.dayHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun TransactionsScreen(
    onEditExpense: (String) -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: TransactionsViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> TransactionsViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var deleteTarget by remember { mutableStateOf<Expense?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.transactions_title),
                subtitle = stringResource(R.string.transactions_subtitle),
            )
            OutlinedTextField(
                value = state.filters.query,
                onValueChange = viewModel::setQuery,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen),
                placeholder = { Text(stringResource(R.string.transactions_search_hint)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    if (state.filters.query.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setQuery("") }) {
                            Icon(
                                Icons.Rounded.Clear,
                                contentDescription = stringResource(R.string.transactions_search_clear),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = ImeAction.Search,
                ),
            )
            Spacer(Modifier.height(10.dp))
            FilterRow(
                state = state,
                viewModel = viewModel,
            )
            if (state.filters.isActive) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            R.string.transactions_showing,
                            state.filteredCount,
                            state.totalCount,
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::clearFilters) {
                        Text(stringResource(R.string.transactions_clear_filters))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.transactions_confirmed_total),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                MoneyText(
                    paise = state.confirmedTotalPaise,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = Spacing.screen),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            if (state.loading) {
                com.mani.envelopex.ui.components.LoadingState()
            } else if (state.groups.isEmpty()) {
                EmptyState(
                    title = if (state.filters.isActive) {
                        stringResource(R.string.transactions_no_results)
                    } else {
                        stringResource(R.string.transactions_empty)
                    },
                    body = if (state.filters.isActive) {
                        stringResource(R.string.transactions_no_results_body)
                    } else {
                        stringResource(R.string.transactions_empty_body)
                    },
                    icon = Icons.Rounded.ReceiptLong,
                    actionLabel = if (state.filters.isActive) {
                        stringResource(R.string.transactions_clear_filters)
                    } else {
                        null
                    },
                    onAction = if (state.filters.isActive) viewModel::clearFilters else null,
                    modifier = Modifier.weight(1f),
                )
            } else {
                TransactionsList(
                    state = state,
                    onEditExpense = onEditExpense,
                    onDelete = { deleteTarget = it },
                    onStatus = viewModel::setExpenseStatus,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    val target = deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.manual_delete_title)) },
            text = { Text(stringResource(R.string.transactions_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteExpense(target.id)
                    deleteTarget = null
                }) {
                    Text(stringResource(R.string.common_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

@Composable
private fun FilterRow(state: TransactionsUiState, viewModel: TransactionsViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        EnvelopeFilterChip(
            envelopes = state.envelopes,
            selectedId = state.filters.envelopeId,
            onSelected = viewModel::setEnvelope,
        )
        StatusFilterChip(
            selected = state.filters.status,
            onSelected = viewModel::setStatus,
        )
        DateChip(
            label = state.filters.fromMillis?.let {
                stringResource(R.string.transactions_from_date, DateUtils.shortDateLabel(it))
            } ?: stringResource(R.string.transactions_date_from),
            selected = state.filters.fromMillis != null,
            onPick = { viewModel.setFromDate(it) },
            initial = state.filters.fromMillis,
        )
        DateChip(
            label = state.filters.toMillis?.let {
                stringResource(R.string.transactions_to_date, DateUtils.shortDateLabel(it))
            } ?: stringResource(R.string.transactions_date_to),
            selected = state.filters.toMillis != null,
            onPick = { viewModel.setToDate(it) },
            initial = state.filters.toMillis,
        )
        if (state.filters.isActive) {
            FilterChip(
                selected = false,
                onClick = viewModel::clearFilters,
                label = { Text(stringResource(R.string.transactions_clear_filters)) },
                leadingIcon = {
                    Icon(Icons.Rounded.Clear, contentDescription = null, modifier = Modifier.size(16.dp))
                },
            )
        }
    }
}

@Composable
private fun EnvelopeFilterChip(
    envelopes: List<Envelope>,
    selectedId: String?,
    onSelected: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = envelopes.firstOrNull { it.id == selectedId }
    Box {
        FilterChip(
            selected = selectedId != null,
            onClick = { expanded = true },
            label = {
                Text(selected?.name ?: stringResource(R.string.transactions_filter_envelope))
            },
            leadingIcon = {
                Icon(Icons.Rounded.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transactions_filter_all_envelopes)) },
                onClick = {
                    onSelected(null)
                    expanded = false
                },
            )
            envelopes.forEach { envelope ->
                DropdownMenuItem(
                    text = { Text(envelope.name) },
                    onClick = {
                        onSelected(envelope.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun StatusFilterChip(
    selected: ExpenseStatus?,
    onSelected: (ExpenseStatus?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { expanded = true },
            label = {
                Text(selected?.let { statusLabel(it) } ?: stringResource(R.string.transactions_filter_status))
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.transactions_filter_all_statuses)) },
                onClick = {
                    onSelected(null)
                    expanded = false
                },
            )
            ExpenseStatus.entries.forEach { status ->
                DropdownMenuItem(
                    text = { Text(statusLabel(status)) },
                    onClick = {
                        onSelected(status)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun statusLabel(status: ExpenseStatus): String = when (status) {
    ExpenseStatus.PENDING -> stringResource(R.string.status_pending)
    ExpenseStatus.CONFIRMED -> stringResource(R.string.status_confirmed)
    ExpenseStatus.CANCELLED -> stringResource(R.string.status_cancelled)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChip(
    label: String,
    selected: Boolean,
    onPick: (Long?) -> Unit,
    initial: Long?,
) {
    var showPicker by remember { mutableStateOf(false) }
    FilterChip(
        selected = selected,
        onClick = { showPicker = true },
        label = { Text(label) },
        leadingIcon = {
            Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
        },
    )
    if (showPicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val selectedMillis = pickerState.selectedDateMillis
                    if (selectedMillis != null) {
                        val localDate = Instant.ofEpochMilli(selectedMillis)
                            .atZone(ZoneOffset.UTC)
                            .toLocalDate()
                        onPick(DateUtils.dateToMillis(localDate))
                    }
                    showPicker = false
                }) {
                    Text(stringResource(R.string.common_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onPick(null)
                    showPicker = false
                }) {
                    Text(stringResource(R.string.transactions_any_date))
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun TransactionsList(
    state: TransactionsUiState,
    onEditExpense: (String) -> Unit,
    onDelete: (Expense) -> Unit,
    onStatus: (String, ExpenseStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val envelopeById = state.snapshot?.envelopes?.associateBy { it.id } ?: emptyMap()
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = Spacing.screen,
            end = Spacing.screen,
            top = 4.dp,
            bottom = 24.dp,
        ),
    ) {
        state.groups.forEach { group ->
            item(key = "day-${group.dayMillis}") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = dayHeader(group.dayMillis),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (group.confirmedTotalPaise > 0L) {
                        Text(
                            text = Money.format(group.confirmedTotalPaise),
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                )
            }
            items(group.expenses, key = { "expense-${it.id}" }) { expense ->
                val envelope = envelopeById[expense.envelopeId]
                Column {
                    TransactionRow(
                        expense = expense,
                        envelopeName = envelope?.name.orEmpty(),
                        envelopeIcon = envelope?.icon ?: "category",
                        envelopeColor = envelope?.colorHex ?: "#6B7280",
                        onClick = { onEditExpense(expense.id) },
                        showDate = false,
                    )
                    if (expense.status == ExpenseStatus.PENDING) {
                        PendingActions(
                            expense = expense,
                            onConfirm = { onStatus(expense.id, ExpenseStatus.CONFIRMED) },
                            onCancel = { onStatus(expense.id, ExpenseStatus.CANCELLED) },
                            onDelete = { onDelete(expense) },
                        )
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingActions(
    expense: Expense,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 52.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.transactions_pending_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .align(Alignment.CenterVertically),
        )
        TextButton(onClick = onConfirm) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(stringResource(R.string.transactions_confirm_pending))
        }
        TextButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.transactions_cancel_pending))
        }
    }
}
