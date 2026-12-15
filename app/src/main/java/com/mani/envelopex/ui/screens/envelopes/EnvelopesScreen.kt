package com.mani.envelopex.ui.screens.envelopes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as lazyItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.EnvelopeIconChoices
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.SectionHeader
import com.mani.envelopex.ui.components.envelopeIcon
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.ui.theme.EnvelopeColorChoices
import com.mani.envelopex.ui.theme.parseColorHex
import com.mani.envelopex.util.Money

private data class EnvelopeEditor(
    val id: String? = null,
    val name: String = "",
    val icon: String = "category",
    val colorHex: String = EnvelopeColorChoices.first(),
    val limitText: String = "",
    val countsTowardDailySpend: Boolean = true,
)

@Composable
fun EnvelopesScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: EnvelopesViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> EnvelopesViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var editor by remember { mutableStateOf<EnvelopeEditor?>(null) }
    var deleteTarget by remember { mutableStateOf<Envelope?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.envelopes_title),
                subtitle = stringResource(R.string.envelopes_subtitle),
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = {
                            editor = EnvelopeEditor(colorHex = EnvelopeColorChoices.first())
                        }) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.envelopes_add),
                            )
                        }
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.common_close),
                            )
                        }
                    }
                },
            )
            when {
                state.loading -> LoadingState()
                state.active.isEmpty() && state.archived.isEmpty() -> EmptyState(
                    title = stringResource(R.string.envelopes_empty),
                    body = stringResource(R.string.envelopes_empty_body),
                    actionLabel = stringResource(R.string.envelopes_add),
                    onAction = {
                        editor = EnvelopeEditor(colorHex = EnvelopeColorChoices.first())
                    },
                    modifier = Modifier.weight(1f),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(
                        start = Spacing.screen,
                        end = Spacing.screen,
                        top = 4.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    lazyItems(state.active, key = { "active-${it.envelope.id}" }) { balance ->
                        EnvelopeManageCard(
                            balance = balance,
                            onEdit = {
                                editor = EnvelopeEditor(
                                    id = balance.envelope.id,
                                    name = balance.envelope.name,
                                    icon = balance.envelope.icon,
                                    colorHex = balance.envelope.colorHex,
                                    limitText = Money.toPlainDecimal(balance.envelope.monthlyLimitPaise),
                                    countsTowardDailySpend = balance.envelope.countsTowardDailySpend,
                                )
                            },
                            onDelete = { deleteTarget = balance.envelope },
                            onMoveUp = { viewModel.move(balance.envelope.id, -1) },
                            onMoveDown = { viewModel.move(balance.envelope.id, 1) },
                        )
                    }
                    if (state.archived.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(6.dp))
                            SectionHeader(title = stringResource(R.string.envelopes_archived_section))
                        }
                        lazyItems(state.archived, key = { "archived-${it.id}" }) { envelope ->
                            ArchivedRow(
                                envelope = envelope,
                                onRestore = { viewModel.restore(envelope.id) },
                            )
                        }
                    }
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

    val currentEditor = editor
    if (currentEditor != null) {
        EnvelopeEditorDialog(
            initial = currentEditor,
            editing = currentEditor.id != null,
            onDismiss = { editor = null },
            onSave = { updated, updateAllocation ->
                if (currentEditor.id == null) {
                    viewModel.add(
                        name = updated.name,
                        icon = updated.icon,
                        colorHex = updated.colorHex,
                        limitPaise = Money.parseToPaise(updated.limitText) ?: 0L,
                        allocateNow = Money.parseToPaise(updated.limitText) ?: 0L,
                        countsTowardDailySpend = updated.countsTowardDailySpend,
                    )
                } else {
                    viewModel.update(
                        envelopeId = currentEditor.id,
                        name = updated.name,
                        icon = updated.icon,
                        colorHex = updated.colorHex,
                        limitPaise = Money.parseToPaise(updated.limitText) ?: 0L,
                        updateCurrentAllocation = updateAllocation,
                        countsTowardDailySpend = updated.countsTowardDailySpend,
                    )
                }
                editor = null
            },
        )
    }

    val target = deleteTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.envelopes_delete_title, target.name)) },
            text = { Text(stringResource(R.string.envelopes_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(target.id)
                    deleteTarget = null
                }) {
                    Text(stringResource(R.string.envelopes_delete_confirm))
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
private fun EnvelopeManageCard(
    balance: EnvelopeBalance,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EnvelopeAvatar(balance.envelope.icon, balance.envelope.colorHex)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = balance.envelope.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = stringResource(R.string.envelopes_balance_label) + " · " +
                            stringResource(R.string.reports_allocated) + " " +
                            Money.format(balance.allocatedPaise) +
                            if (!balance.envelope.countsTowardDailySpend) {
                                " · " + stringResource(R.string.envelopes_excluded_daily)
                            } else {
                                ""
                            },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(
                        paise = balance.balancePaise,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = stringResource(R.string.common_left),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onMoveUp) {
                    Icon(
                        Icons.Rounded.ArrowUpward,
                        contentDescription = stringResource(R.string.common_move_up),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onMoveDown) {
                    Icon(
                        Icons.Rounded.ArrowDownward,
                        contentDescription = stringResource(R.string.common_move_down),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Rounded.Edit,
                        contentDescription = stringResource(R.string.common_edit),
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = stringResource(R.string.common_delete),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedRow(envelope: Envelope, onRestore: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EnvelopeAvatar(envelope.icon, envelope.colorHex, size = 32.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(text = envelope.name, style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.envelopes_inactive),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRestore) {
                Text(stringResource(R.string.envelopes_restore))
            }
        }
    }
}

@Composable
private fun EnvelopeEditorDialog(
    initial: EnvelopeEditor,
    editing: Boolean,
    onDismiss: () -> Unit,
    onSave: (EnvelopeEditor, Boolean) -> Unit,
) {
    var name by remember(initial) { mutableStateOf(initial.name) }
    var icon by remember(initial) { mutableStateOf(initial.icon) }
    var color by remember(initial) { mutableStateOf(initial.colorHex) }
    var limit by remember(initial) { mutableStateOf(initial.limitText) }
    var updateAllocation by remember(initial) { mutableStateOf(editing) }
    var countsTowardDailySpend by remember(initial) { mutableStateOf(initial.countsTowardDailySpend) }
    val limitValid = limit.isBlank() || Money.parseToPaise(limit) != null
    val canSave = name.isNotBlank() && limitValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (editing) R.string.envelopes_edit else R.string.envelopes_new
                )
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(32) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.envelopes_name_label)) },
                    placeholder = { Text(stringResource(R.string.envelopes_name_placeholder)) },
                    singleLine = true,
                    isError = name.isBlank(),
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.envelopes_icon_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EnvelopeIconChoices, key = { it.key }) { option ->
                        val selected = icon == option.key
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer
                                )
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable {
                                    icon = option.key
                                    if (!editing && option.key == "savings") {
                                        countsTowardDailySpend = false
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.key,
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.envelopes_color_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EnvelopeColorChoices.forEach { hex ->
                        val selected = color == hex
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(parseColorHex(hex))
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable { color = hex },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = limit,
                    onValueChange = { limit = Money.sanitizeInput(it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.envelopes_limit_label)) },
                    prefix = { Text(stringResource(R.string.currency_symbol)) },
                    singleLine = true,
                    isError = !limitValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(14.dp),
                )
                if (editing) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = updateAllocation,
                            onCheckedChange = { updateAllocation = it },
                        )
                        Text(
                            text = stringResource(R.string.envelopes_update_allocation),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = countsTowardDailySpend,
                        onCheckedChange = { countsTowardDailySpend = it },
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.envelopes_counts_toward_daily),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = stringResource(R.string.envelopes_counts_toward_daily_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            icon = icon,
                            colorHex = color,
                            limitText = limit,
                            countsTowardDailySpend = countsTowardDailySpend,
                        ),
                        updateAllocation,
                    )
                },
                enabled = canSave,
            ) {
                Text(stringResource(R.string.common_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_cancel))
            }
        },
    )
}
