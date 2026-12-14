package com.mani.envelopex.ui.screens.pay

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.DateUtils

@Composable
fun PendingScreen(
    onBack: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: PendingViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> PendingViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.messages.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader(
                title = stringResource(R.string.pay_pending_title),
                subtitle = stringResource(R.string.pay_pending_body),
                trailing = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.common_close),
                        )
                    }
                },
            )
            when {
                state.loading -> LoadingState()
                state.pending.isEmpty() -> EmptyState(
                    title = stringResource(R.string.pay_pending_empty),
                    body = stringResource(R.string.home_recent_empty_body),
                    icon = Icons.Rounded.Schedule,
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
                    items(state.pending, key = { it.id }) { expense ->
                        PendingCard(
                            expense = expense,
                            envelopeName = state.envelopes[expense.envelopeId]?.name.orEmpty(),
                            envelopeIcon = state.envelopes[expense.envelopeId]?.icon ?: "category",
                            envelopeColor = state.envelopes[expense.envelopeId]?.colorHex ?: "#6B7280",
                            onConfirm = { viewModel.confirm(expense.id) },
                            onCancel = { viewModel.cancel(expense.id) },
                            onDelete = { viewModel.delete(expense.id) },
                        )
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
private fun PendingCard(
    expense: Expense,
    envelopeName: String,
    envelopeIcon: String,
    envelopeColor: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EnvelopeAvatar(envelopeIcon, envelopeColor)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = expense.payeeName.ifBlank { envelopeName },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = envelopeName + " · " + DateUtils.dateLabel(expense.timestamp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MoneyText(
                    paise = expense.amountPaise,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (!expense.note.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = expense.note.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.common_delete))
                }
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.pay_pending_cancel))
                }
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.pay_pending_confirm))
                }
            }
        }
    }
}
