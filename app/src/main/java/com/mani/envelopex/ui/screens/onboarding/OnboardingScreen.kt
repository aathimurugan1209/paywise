package com.mani.envelopex.ui.screens.onboarding

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mail
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.EnvelopeAvatar
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.Money
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.stringResource
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen() {
    val container = LocalAppContainer.current
    val viewModel: OnboardingViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> OnboardingViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var editingKey by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.errorMessage) {
        val message = state.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearError()
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
        ) {
            StepProgress(currentStep = state.step)
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = state.step,
                    transitionSpec = {
                        (fadeIn() + slideInHorizontally { it / 6 })
                            .togetherWith(fadeOut() + slideOutHorizontally { -it / 6 })
                    },
                    label = "onboardingStep",
                ) { step ->
                    when (step) {
                        0 -> SalaryStep(state, viewModel)
                        1 -> SplitStep(
                            state = state,
                            onModeChanged = viewModel::onModeChanged,
                            onPercentChanged = viewModel::onPercentChanged,
                            onEditAmount = { key -> editingKey = key },
                            onReset = viewModel::resetSuggestedSplit,
                        )
                        else -> RolloverStep(state, viewModel::onRolloverRuleChanged)
                    }
                }
            }
            BottomActions(
                state = state,
                onBack = viewModel::previousStep,
                onNext = {
                    if (state.step == 2) viewModel.startBudgeting() else viewModel.nextStep()
                },
            )
        }
    }

    val editingEntry = state.entries.firstOrNull { it.key == editingKey }
    if (editingEntry != null) {
        AmountEditDialog(
            entry = editingEntry,
            onDismiss = { editingKey = null },
            onSave = { amount ->
                viewModel.onAmountChanged(editingEntry.key, amount)
                editingKey = null
            },
        )
    }
}

@Composable
private fun StepProgress(currentStep: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.screen, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.onboarding_step_of, currentStep + 1, 3),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .background(
                            color = when {
                                index <= currentStep -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = CircleShape,
                        ),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(
                R.string.onboarding_step_salary_title,
                R.string.onboarding_step_split_title,
                R.string.onboarding_step_rollover_title,
            ).forEachIndexed { index, label ->
                Text(
                    text = stringResource(label),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (index == currentStep) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

@Composable
private fun SalaryStep(state: OnboardingUiState, viewModel: OnboardingViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(12.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Mail,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_title),
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_welcome_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        Text(
            text = stringResource(R.string.onboarding_salary_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.onboarding_salary_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = state.salaryText,
            onValueChange = viewModel::onSalaryChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.onboarding_salary_label)) },
            prefix = { Text(stringResource(R.string.currency_symbol)) },
            placeholder = { Text(stringResource(R.string.onboarding_salary_placeholder)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = state.salaryText.isNotEmpty() && !state.salaryValid,
            supportingText = {
                if (state.salaryText.isNotEmpty() && !state.salaryValid) {
                    Text(stringResource(R.string.onboarding_salary_error))
                } else {
                    Text(stringResource(R.string.onboarding_salary_step_hint))
                }
            },
            shape = RoundedCornerShape(16.dp),
        )
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.onboarding_credit_day_label),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = stringResource(R.string.onboarding_credit_day_value, state.creditDay),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
        Slider(
            value = state.creditDay.toFloat(),
            onValueChange = { viewModel.onCreditDayChanged(it.roundToInt()) },
            valueRange = 1f..31f,
            steps = 29,
        )
        Text(
            text = stringResource(R.string.onboarding_credit_day_hint, state.creditDay),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        InfoCard(
            title = stringResource(R.string.settings_privacy),
            body = stringResource(R.string.onboarding_privacy),
            icon = Icons.Rounded.Lock,
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SplitStep(
    state: OnboardingUiState,
    onModeChanged: (SplitMode) -> Unit,
    onPercentChanged: (String, Int) -> Unit,
    onEditAmount: (String) -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_split_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.onboarding_split_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.mode == SplitMode.PERCENT,
                onClick = { onModeChanged(SplitMode.PERCENT) },
                label = { Text(stringResource(R.string.onboarding_percentages)) },
            )
            FilterChip(
                selected = state.mode == SplitMode.AMOUNT,
                onClick = { onModeChanged(SplitMode.AMOUNT) },
                label = { Text(stringResource(R.string.onboarding_fixed_amounts)) },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onReset) {
                Text(stringResource(R.string.onboarding_reset_split))
            }
        }
        Text(
            text = stringResource(R.string.onboarding_split_step_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(14.dp))
        state.entries.forEach { entry ->
            SplitEntryCard(
                entry = entry,
                mode = state.mode,
                salary = state.salaryPaise,
                onPercentChanged = { onPercentChanged(entry.key, it) },
                onEditAmount = { onEditAmount(entry.key) },
            )
            Spacer(Modifier.height(10.dp))
        }
        Spacer(Modifier.height(6.dp))
        UnallocatedCard(state)
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.onboarding_percent_total, state.totalPercent),
                style = MaterialTheme.typography.labelMedium,
                color = if (state.totalPercent == 100) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = stringResource(
                    R.string.onboarding_split_total,
                    Money.format(state.totalAllocatedPaise),
                    Money.format(state.salaryPaise),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SplitEntryCard(
    entry: SplitEntry,
    mode: SplitMode,
    salary: Long,
    onPercentChanged: (Int) -> Unit,
    onEditAmount: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EnvelopeAvatar(entry.icon, entry.colorHex, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Text(
                    text = entry.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Column(horizontalAlignment = Alignment.End) {
                    MoneyText(
                        paise = entry.amountPaise,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.onboarding_percent_slider, entry.percent),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (mode == SplitMode.AMOUNT) {
                    IconButton(onClick = onEditAmount, modifier = Modifier.size(40.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(
                                R.string.onboarding_edit_amount,
                                entry.name,
                            ),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            if (mode == SplitMode.PERCENT) {
                Slider(
                    value = entry.percent.toFloat(),
                    onValueChange = { onPercentChanged(it.roundToInt()) },
                    valueRange = 0f..100f,
                    steps = 99,
                )
            } else {
                Text(
                    text = stringResource(R.string.onboarding_edit_amounts_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (mode == SplitMode.PERCENT && salary <= 0L) {
                Text(
                    text = stringResource(R.string.onboarding_need_salary),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun UnallocatedCard(state: OnboardingUiState) {
    val unallocated = state.unallocatedPaise
    val isExact = unallocated == 0L && state.salaryValid
    val isOver = unallocated < 0L
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = when {
            isExact -> MaterialTheme.colorScheme.primaryContainer
            isOver -> MaterialTheme.colorScheme.errorContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.onboarding_unallocated),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = when {
                        !state.salaryValid -> stringResource(R.string.onboarding_salary_error)
                        isExact -> stringResource(R.string.onboarding_allocated)
                        isOver -> stringResource(
                            R.string.onboarding_split_over,
                            Money.format(-unallocated),
                        )
                        else -> stringResource(
                            R.string.onboarding_split_remaining,
                            Money.format(unallocated),
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isOver) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            MoneyText(
                paise = unallocated,
                style = MaterialTheme.typography.titleLarge,
                color = if (isExact) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun RolloverStep(state: OnboardingUiState, onRuleChanged: (RolloverRule) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_rollover_title),
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.onboarding_first_month),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        RolloverOption(
            selected = state.rolloverRule == RolloverRule.CARRY,
            title = stringResource(R.string.onboarding_rollover_carry),
            body = stringResource(R.string.onboarding_rollover_desc_carry),
            onClick = { onRuleChanged(RolloverRule.CARRY) },
        )
        Spacer(Modifier.height(10.dp))
        RolloverOption(
            selected = state.rolloverRule == RolloverRule.MOVE_TO_SAVINGS,
            title = stringResource(R.string.onboarding_rollover_savings),
            body = stringResource(R.string.onboarding_rollover_desc_savings),
            onClick = { onRuleChanged(RolloverRule.MOVE_TO_SAVINGS) },
        )
        Spacer(Modifier.height(10.dp))
        RolloverOption(
            selected = state.rolloverRule == RolloverRule.RESET,
            title = stringResource(R.string.onboarding_rollover_reset),
            body = stringResource(R.string.onboarding_rollover_desc_reset),
            onClick = { onRuleChanged(RolloverRule.RESET) },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.onboarding_rollover_footer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(24.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = stringResource(R.string.onboarding_salary_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.home_salary),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    MoneyText(state.salaryPaise, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.onboarding_allocated),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    MoneyText(state.totalAllocatedPaise, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.onboarding_credit_day_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(R.string.onboarding_credit_day_value, state.creditDay),
                        style = MaterialTheme.typography.titleSmall,
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        InfoCard(
            title = stringResource(R.string.onboarding_cat_savings),
            body = stringResource(R.string.onboarding_savings_note),
            icon = Icons.Rounded.Lock,
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun RolloverOption(
    selected: Boolean,
    title: String,
    body: String,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected = selected, onClick = null)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BottomActions(
    state: OnboardingUiState,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.screen, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.step > 0) {
                TextButton(onClick = onBack, enabled = !state.saving) {
                    Text(stringResource(R.string.onboarding_back))
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = onNext,
                enabled = state.canContinue && !state.saving,
                modifier = Modifier.height(52.dp),
            ) {
                if (state.saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.onboarding_starting))
                } else {
                    Text(
                        stringResource(
                            if (state.step == 2) R.string.onboarding_start else R.string.onboarding_continue
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AmountEditDialog(
    entry: SplitEntry,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit,
) {
    var text by remember(entry.key) { mutableStateOf(Money.toPlainDecimal(entry.amountPaise)) }
    var isError by remember(entry.key) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.onboarding_amount_dialog_title, entry.name))
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = Money.sanitizeInput(it)
                    isError = false
                },
                label = { Text(stringResource(R.string.common_amount)) },
                prefix = { Text(stringResource(R.string.currency_symbol)) },
                singleLine = true,
                isError = isError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                val parsed = Money.parseToPaise(text)
                if (parsed == null || parsed < 0L) {
                    isError = true
                } else {
                    onSave(parsed)
                }
            }) {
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
