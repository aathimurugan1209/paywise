package com.mani.envelopex.ui.screens.transfers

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.Transfer
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.SectionHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money

@Composable
fun TransfersScreen(onBack: () -> Unit) {
    val container = LocalAppContainer.current
    val viewModel: TransfersViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> TransfersViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var fromId by remember { mutableStateOf<String?>(null) }
    var toId by remember { mutableStateOf<String?>(null) }
    var amountText by remember { mutableStateOf("") }

    LaunchedEffect(state.balances) {
        if (fromId == null) fromId = state.balances.firstOrNull()?.envelope?.id
        if (toId == null) {
            toId = state.balances.firstOrNull { it.envelope.id != fromId }?.envelope?.id
        }
    }
    LaunchedEffect(Unit) {
        viewModel.messages.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    val fromBalance = state.balances.firstOrNull { it.envelope.id == fromId }
    val amountPaise = Money.parseToPaise(amountText) ?: 0L

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.transfers_title),
                subtitle = stringResource(R.string.transfers_subtitle),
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
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = Spacing.screen,
                        end = Spacing.screen,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                EnvelopeSelector(
                                    label = stringResource(R.string.transfers_from),
                                    balances = state.balances,
                                    selectedId = fromId,
                                    onSelect = { fromId = it },
                                )
                                Spacer(Modifier.height(8.dp))
                                Icon(
                                    Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                )
                                Spacer(Modifier.height(8.dp))
                                EnvelopeSelector(
                                    label = stringResource(R.string.transfers_to),
                                    balances = state.balances.filter { it.envelope.id != fromId },
                                    selectedId = toId,
                                    onSelect = { toId = it },
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = amountText,
                                    onValueChange = { amountText = Money.sanitizeInput(it) },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(stringResource(R.string.transfers_amount)) },
                                    prefix = { Text(stringResource(R.string.currency_symbol)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                if (fromBalance != null) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = stringResource(
                                            R.string.transfers_available,
                                            Money.format(fromBalance.balancePaise),
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        viewModel.move(fromId, toId, amountPaise)
                                        amountText = ""
                                    },
                                    enabled = amountPaise > 0L && fromId != null && toId != null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp),
                                ) {
                                    Text(stringResource(R.string.transfers_move))
                                }
                            }
                        }
                    }
                    item {
                        if (fromBalance != null && amountPaise > fromBalance.balancePaise) {
                            InfoCard(
                                title = stringResource(R.string.home_negative_hint),
                                body = stringResource(
                                    R.string.transfers_over,
                                    fromBalance.envelope.name,
                                ),
                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                    item {
                        Spacer(Modifier.height(4.dp))
                        SectionHeader(title = stringResource(R.string.transfers_history))
                    }
                    if (state.transfers.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.transfers_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp),
                            )
                        }
                    } else {
                        items(state.transfers, key = { "transfer-${it.id}" }) { transfer ->
                            TransferRow(
                                transfer = transfer,
                                fromName = state.envelopes[transfer.fromEnvelopeId]?.name.orEmpty(),
                                toName = state.envelopes[transfer.toEnvelopeId]?.name.orEmpty(),
                                onDelete = { viewModel.deleteTransfer(transfer.id) },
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
}

@Composable
private fun EnvelopeSelector(
    label: String,
    balances: List<EnvelopeBalance>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = balances.firstOrNull { it.envelope.id == selectedId }
    Box {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
        ) {
            if (selected != null) {
                EnvelopeAvatar(selected.envelope.icon, selected.envelope.colorHex, size = 24.dp)
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = selected?.envelope?.name ?: label,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            balances.forEach { balance ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(balance.envelope.name, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = Money.format(balance.balancePaise),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    },
                    onClick = {
                        onSelect(balance.envelope.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun TransferRow(
    transfer: Transfer,
    fromName: String,
    toName: String,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.transfers_note, fromName, toName),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = DateUtils.dateLabel(transfer.timestamp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            MoneyText(
                paise = transfer.amountPaise,
                style = MaterialTheme.typography.titleSmall,
            )
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.transfers_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
