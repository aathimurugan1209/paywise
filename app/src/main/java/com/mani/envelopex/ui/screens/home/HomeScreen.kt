package com.mani.envelopex.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.DashboardSummary
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.AnimatedProgressBar
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.EnvelopeCard
import com.mani.envelopex.ui.components.ErrorState
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.PendingBanner
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.SectionHeader
import com.mani.envelopex.ui.components.TransactionRow
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money

@Composable
fun HomeScreen(
    onPayEnvelope: (String) -> Unit,
    onAddExpense: () -> Unit,
    onManageEnvelopes: () -> Unit,
    onNewCycle: () -> Unit,
    onViewTransactions: () -> Unit,
    onPendingReview: () -> Unit,
    onEditExpense: (String) -> Unit,
    onViewReport: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: HomeViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> HomeViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()

    when {
        state.loading -> LoadingState()
        state.summary == null -> ErrorState(
            title = stringResource(R.string.error_database),
            body = stringResource(R.string.error_no_cycle),
        )
        else -> HomeContent(
            summary = state.summary!!,
            pendingCount = state.pendingCount,
            onPayEnvelope = onPayEnvelope,
            onAddExpense = onAddExpense,
            onManageEnvelopes = onManageEnvelopes,
            onNewCycle = onNewCycle,
            onViewTransactions = onViewTransactions,
            onPendingReview = onPendingReview,
            onEditExpense = onEditExpense,
            onViewReport = onViewReport,
        )
    }
}

@Composable
private fun HomeContent(
    summary: DashboardSummary,
    pendingCount: Int,
    onPayEnvelope: (String) -> Unit,
    onAddExpense: () -> Unit,
    onManageEnvelopes: () -> Unit,
    onNewCycle: () -> Unit,
    onViewTransactions: () -> Unit,
    onPendingReview: () -> Unit,
    onEditExpense: (String) -> Unit,
    onViewReport: () -> Unit,
) {
    val envelopeById: Map<String, Envelope> = summary.allEnvelopes.associateBy { it.id }
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            ScreenHeader(
                title = stringResource(R.string.home_title),
                subtitle = DateUtils.monthLabel(summary.cycle.yearMonth) + " · " +
                    if (summary.daysLeft == 1) {
                        stringResource(R.string.home_day_left)
                    } else {
                        stringResource(R.string.home_days_left, summary.daysLeft)
                    },
                trailing = {
                    IconButton(onClick = onManageEnvelopes) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_envelopes),
                        )
                    }
                },
            )
        }
        item {
            HeroSummaryCard(
                summary = summary,
                onViewReport = onViewReport,
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
            Spacer(Modifier.height(16.dp))
        }
        if (pendingCount > 0) {
            item {
                PendingBanner(
                    count = pendingCount,
                    onReview = onPendingReview,
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                )
                Spacer(Modifier.height(8.dp))
            }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onAddExpense,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.home_add_manual))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = onNewCycle) {
                    Icon(
                        Icons.Rounded.Savings,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.home_new_cycle))
                }
            }
        }
        item {
            SectionHeader(
                title = stringResource(R.string.home_envelopes),
                actionLabel = stringResource(R.string.home_manage_envelopes),
                onAction = onManageEnvelopes,
                modifier = Modifier.padding(horizontal = Spacing.screen, vertical = 4.dp),
            )
        }
        if (summary.envelopeBalances.isEmpty()) {
            item {
                EmptyState(
                    title = stringResource(R.string.home_no_envelopes),
                    body = stringResource(R.string.home_no_envelopes_body),
                    actionLabel = stringResource(R.string.envelopes_add),
                    onAction = onManageEnvelopes,
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                )
            }
        } else {
            items(summary.envelopeBalances, key = { it.envelope.id }) { balance ->
                EnvelopeCard(
                    balance = balance,
                    onClick = { onPayEnvelope(balance.envelope.id) },
                    modifier = Modifier.padding(horizontal = Spacing.screen, vertical = 5.dp),
                )
            }
        }
        item {
            if (summary.unallocatedPaise > 0L) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Payments,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                R.string.home_unallocated_warning,
                                Money.format(summary.unallocatedPaise),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            SectionHeader(
                title = stringResource(R.string.home_recent),
                actionLabel = stringResource(R.string.home_view_all),
                onAction = onViewTransactions,
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
        }
        if (summary.recentExpenses.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Text(
                        text = stringResource(R.string.home_no_transactions),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(summary.recentExpenses, key = { "expense-${it.id}" }) { expense ->
                val envelope = envelopeById[expense.envelopeId]
                Column(Modifier.padding(horizontal = Spacing.screen)) {
                    TransactionRow(
                        expense = expense,
                        envelopeName = envelope?.name.orEmpty(),
                        envelopeIcon = envelope?.icon ?: "category",
                        envelopeColor = envelope?.colorHex ?: "#6B7280",
                        onClick = { onEditExpense(expense.id) },
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun HeroSummaryCard(
    summary: DashboardSummary,
    onViewReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gradient = Brush.linearGradient(
        colors = listOf(Color(0xFF0E7C66), Color(0xFF075243)),
    )
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_remaining),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                    MoneyText(
                        paise = summary.remainingPaise,
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        negativeColor = Color(0xFFFFDAD1),
                        animate = true,
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White.copy(alpha = 0.14f),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.End,
                    ) {
                        Text(
                            text = stringResource(R.string.home_safe_to_spend),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.75f),
                        )
                        Text(
                            text = Money.format(summary.safePerDayPaise),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(R.string.common_per_day),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            AnimatedProgressBar(
                fraction = if (summary.salaryPaise > 0L) {
                    (summary.spentPaise.toFloat() / summary.salaryPaise.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                },
                color = Color(0xFFFFB4A0),
                trackColor = Color.White.copy(alpha = 0.18f),
                height = 10.dp,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(
                        R.string.home_progress_of_salary,
                        Money.format(summary.spentPaise),
                        Money.format(summary.salaryPaise),
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onViewReport) {
                    Text(
                        text = stringResource(R.string.home_view_report),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.TrendingUp,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (summary.daysLeft == 1) {
                            stringResource(R.string.home_day_left)
                        } else {
                            stringResource(R.string.home_days_left, summary.daysLeft)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                Text(
                    text = DateUtils.monthLabel(summary.cycle.yearMonth),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.8f),
                )
            }
        }
    }
}
