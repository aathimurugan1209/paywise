package com.mani.envelopex.ui.screens.cycle

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.RolloverCalculator
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.ui.theme.LocalExtendedColors
import com.mani.envelopex.util.Money
import kotlin.math.roundToInt

@Composable
fun NewCycleScreen(
    onBack: () -> Unit,
    onStarted: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: NewCycleViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> NewCycleViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.events.collect {
            onStarted()
        }
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (state.loading) {
            LoadingState()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                ScreenHeader(
                    title = stringResource(R.string.cycle_title),
                    subtitle = stringResource(R.string.cycle_subtitle),
                    trailing = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.common_close),
                            )
                        }
                    },
                )
                Column(Modifier.padding(horizontal = Spacing.screen)) {
                    OutlinedTextField(
                        value = state.salaryText,
                        onValueChange = viewModel::onSalaryChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.cycle_salary_label)) },
                        prefix = { Text(stringResource(R.string.currency_symbol)) },
                        singleLine = true,
                        isError = state.salaryText.isNotEmpty() && !state.salaryValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.onboarding_credit_day_label),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.onboarding_credit_day_value,
                                    state.creditDay,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Slider(
                        value = state.creditDay.toFloat(),
                        onValueChange = { viewModel.onCreditDayChanged(it.roundToInt()) },
                        valueRange = 1f..31f,
                        steps = 29,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.cycle_rollover_label),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    RolloverChoice(
                        title = stringResource(R.string.settings_rollover_carry),
                        selected = state.rule == RolloverRule.CARRY,
                        onClick = { viewModel.onRuleChanged(RolloverRule.CARRY) },
                    )
                    Spacer(Modifier.height(6.dp))
                    RolloverChoice(
                        title = stringResource(R.string.settings_rollover_savings),
                        selected = state.rule == RolloverRule.MOVE_TO_SAVINGS,
                        onClick = { viewModel.onRuleChanged(RolloverRule.MOVE_TO_SAVINGS) },
                    )
                    Spacer(Modifier.height(6.dp))
                    RolloverChoice(
                        title = stringResource(R.string.settings_rollover_reset),
                        selected = state.rule == RolloverRule.RESET,
                        onClick = { viewModel.onRuleChanged(RolloverRule.RESET) },
                    )
                    Spacer(Modifier.height(12.dp))
                    RolloverPreview(state)
                    Spacer(Modifier.height(18.dp))
                    state.entries.forEach { entry ->
                        CycleEntryRow(
                            entry = entry,
                            onPercentChanged = { viewModel.onPercentChanged(entry.envelope.id, it) },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.cycle_percent_total, state.totalPercent),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.totalPercent == 100) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = Money.format(state.totalAllocatedPaise),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.totalPercent != 100) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.onboarding_split_error),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = viewModel::start,
                        enabled = state.canStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        if (state.starting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.common_loading))
                        } else {
                            Text(stringResource(R.string.cycle_start))
                        }
                    }
                    Spacer(Modifier.height(28.dp))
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
private fun RolloverChoice(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(6.dp))
            Text(text = title, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RolloverPreview(state: NewCycleUiState) {
    val snapshot = state.snapshot ?: return
    if (snapshot.envelopeBalances.isEmpty()) {
        InfoCard(
            title = stringResource(R.string.cycle_previous),
            body = stringResource(R.string.cycle_no_previous),
            icon = Icons.Rounded.Savings,
        )
        return
    }
    val savingsId = snapshot.envelopes.firstOrNull { it.icon == "savings" }?.id
    val plan = RolloverCalculator.plan(snapshot.envelopeBalances, state.rule, savingsId)
    val title: String
    val body: String
    when (state.rule) {
        RolloverRule.CARRY -> {
            title = stringResource(R.string.settings_rollover_carry)
            body = stringResource(
                R.string.cycle_carry_preview,
                Money.format(RolloverCalculator.previewTotal(plan)),
            )
        }
        RolloverRule.MOVE_TO_SAVINGS -> {
            title = stringResource(R.string.settings_rollover_savings)
            body = stringResource(R.string.cycle_savings_preview, Money.format(plan.toSavingsPaise))
        }
        RolloverRule.RESET -> {
            title = stringResource(R.string.settings_rollover_reset)
            body = stringResource(R.string.cycle_reset_preview)
        }
    }
    InfoCard(
        title = title,
        body = body,
        icon = Icons.Rounded.Lock,
        containerColor = LocalExtendedColors.current.successContainer,
        contentColor = LocalExtendedColors.current.onSuccessContainer,
    )
}

@Composable
private fun CycleEntryRow(
    entry: CycleEntry,
    onPercentChanged: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EnvelopeAvatar(entry.envelope.icon, entry.envelope.colorHex, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = entry.envelope.name,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = Money.format(entry.amountPaise),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .background(
                            MaterialTheme.colorScheme.secondaryContainer,
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_percent_slider, entry.percent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Slider(
                value = entry.percent.toFloat(),
                onValueChange = { onPercentChanged(it.roundToInt()) },
                valueRange = 0f..100f,
                steps = 99,
            )
        }
    }
}
