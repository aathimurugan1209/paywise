package com.mani.envelopex.ui.screens.reports

import android.content.Intent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.ChartEmpty
import com.mani.envelopex.ui.components.DailyBarChart
import com.mani.envelopex.ui.components.DonutChart
import com.mani.envelopex.ui.components.DonutLegend
import com.mani.envelopex.ui.components.EmptyState
import com.mani.envelopex.ui.components.LoadingState
import com.mani.envelopex.ui.components.MoneyText
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.SectionHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.ui.theme.LocalExtendedColors
import com.mani.envelopex.ui.theme.parseColorHex
import com.mani.envelopex.util.ChartMath
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money

@Composable
fun ReportsScreen() {
    val container = LocalAppContainer.current
    val viewModel: ReportsViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> ReportsViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val csvReady = stringResource(R.string.reports_export_done)
    val exportError = stringResource(R.string.reports_export_error)

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ReportsEvent.CsvReady -> {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, event.uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    runCatching {
                        context.startActivity(
                            Intent.createChooser(share, context.getString(R.string.reports_export_share))
                        )
                    }
                    snackbarHostState.showSnackbar(csvReady)
                }
                ReportsEvent.CsvError -> snackbarHostState.showSnackbar(exportError)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        when {
            state.loading -> LoadingState()
            state.cycles.isEmpty() -> EmptyState(
                title = stringResource(R.string.reports_empty),
                body = stringResource(R.string.reports_empty_body),
                icon = Icons.Rounded.BarChart,
                modifier = Modifier.fillMaxSize(),
            )
            else -> ReportsContent(
                state = state,
                onSelectCycle = viewModel::selectCycle,
                onExport = viewModel::exportCsv,
            )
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
private fun ReportsContent(
    state: ReportsUiState,
    onSelectCycle: (String) -> Unit,
    onExport: () -> Unit,
) {
    val snapshot = state.snapshot
    val extended = LocalExtendedColors.current
    var monthMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item {
            ScreenHeader(
                title = stringResource(R.string.reports_title),
                subtitle = stringResource(R.string.reports_subtitle),
                trailing = {
                    Box {
                        TextButton(onClick = { monthMenu = true }) {
                            Text(
                                text = state.selected?.let { DateUtils.monthShortLabel(it.yearMonth) }
                                    ?: stringResource(R.string.reports_month),
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                        }
                        DropdownMenu(expanded = monthMenu, onDismissRequest = { monthMenu = false }) {
                            state.cycles.forEach { cycle ->
                                DropdownMenuItem(
                                    text = { Text(DateUtils.monthLabel(cycle.yearMonth)) },
                                    onClick = {
                                        onSelectCycle(cycle.id)
                                        monthMenu = false
                                    },
                                )
                            }
                        }
                    }
                },
            )
        }
        if (snapshot == null) {
            item {
                EmptyState(
                    title = stringResource(R.string.reports_empty),
                    body = stringResource(R.string.reports_empty_body),
                    icon = Icons.Rounded.BarChart,
                )
            }
            return@LazyColumn
        }

        item {
            SummaryCard(snapshot, modifier = Modifier.padding(horizontal = Spacing.screen))
            Spacer(Modifier.height(16.dp))
        }

        item {
            SectionHeader(
                title = stringResource(R.string.reports_by_envelope),
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
        }
        item {
            val spentBalances = snapshot.envelopeBalances.filter { it.spentPaise > 0L }
            if (spentBalances.isEmpty()) {
                ChartEmpty(
                    title = stringResource(R.string.reports_no_spending),
                    body = stringResource(R.string.reports_no_spending_body),
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                )
            } else {
                val triples = spentBalances.mapIndexed { index, balance ->
                    Triple(
                        balance.envelope.name,
                        balance.spentPaise,
                        extended.chartPalette[index % extended.chartPalette.size].toArgb(),
                    )
                }
                val slices = ChartMath.donutSlices(triples)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DonutChart(
                        slices = slices,
                        centerLabel = stringResource(R.string.reports_donut_center),
                        centerValue = Money.format(snapshot.totalSpentPaise),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    DonutLegend(
                        rows = slices.map { it to it.label },
                        modifier = Modifier.weight(1.1f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        item {
            SectionHeader(
                title = stringResource(R.string.reports_daily),
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
        }
        item {
            DailySection(snapshot, Modifier.padding(horizontal = Spacing.screen))
            Spacer(Modifier.height(16.dp))
        }

        if (state.topPayees.isNotEmpty()) {
            item {
                SectionHeader(
                    title = stringResource(R.string.reports_top_payees),
                    modifier = Modifier.padding(horizontal = Spacing.screen),
                )
            }
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        state.topPayees.forEach { payee ->
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = payee.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = stringResource(R.string.reports_payee_count, payee.count),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                MoneyText(
                                    paise = payee.totalPaise,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        item {
            SectionHeader(
                title = stringResource(R.string.reports_breakdown),
                modifier = Modifier.padding(horizontal = Spacing.screen),
            )
        }
        item {
            BreakdownTable(snapshot, Modifier.padding(horizontal = Spacing.screen))
            Spacer(Modifier.height(20.dp))
        }

        item {
            OutlinedButton(
                onClick = onExport,
                enabled = !state.exporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen),
            ) {
                Icon(
                    Icons.Rounded.FileDownload,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reports_export_csv))
            }
        }
    }
}

@Composable
private fun SummaryCard(snapshot: MonthSnapshot, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = snapshot.cycle.yearMonth.let { DateUtils.monthLabel(it) },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                MoneyText(
                    paise = snapshot.totalSpentPaise,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.reports_spent),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    modifier = Modifier.padding(bottom = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(
                        R.string.reports_of_salary,
                        Money.percent(snapshot.totalSpentPaise, snapshot.cycle.salaryAmountPaise).toString(),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.2f))
            Spacer(Modifier.height(10.dp))
            Row {
                SummaryMetric(
                    label = stringResource(R.string.reports_allocated),
                    value = Money.format(snapshot.totalAllocatedPaise),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.reports_balance),
                    value = Money.format(snapshot.totalRemainingPaise),
                    modifier = Modifier.weight(1f),
                )
                SummaryMetric(
                    label = stringResource(R.string.reports_avg_day),
                    value = Money.format(
                        run {
                            val elapsed = (DateUtils.daysInMonth(snapshot.cycle.yearMonth) -
                                snapshot.daysLeft + 1).coerceAtLeast(1)
                            snapshot.totalSpentPaise / elapsed
                        }
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DailySection(snapshot: MonthSnapshot, modifier: Modifier = Modifier) {
    val days = DateUtils.daysInMonth(snapshot.cycle.yearMonth)
    val todayDay = if (DateUtils.yearMonthKey() == snapshot.cycle.yearMonth) {
        DateUtils.today().dayOfMonth
    } else {
        0
    }
    val bars = ChartMath.dailyBars(snapshot.dailySpentPaise, days, todayDay)
    val peak = bars.maxOfOrNull { it.amountPaise } ?: 0L
    val activeDays = bars.count { it.amountPaise > 0L }
    val average = if (activeDays > 0) snapshot.totalSpentPaise / activeDays else 0L
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniMetric(
                label = stringResource(R.string.reports_avg_day),
                value = Money.format(average),
                modifier = Modifier.weight(1f),
            )
            MiniMetric(
                label = stringResource(R.string.reports_peak_day),
                value = Money.format(peak),
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(10.dp))
        DailyBarChart(bars = bars)
    }
}

@Composable
private fun MiniMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun BreakdownTable(snapshot: MonthSnapshot, modifier: Modifier = Modifier) {
    val rows = snapshot.envelopeBalances.filter {
        it.allocatedPaise != 0L || it.spentPaise != 0L
    }
    if (rows.isEmpty()) {
        Text(
            text = stringResource(R.string.reports_table_empty),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 8.dp),
        )
        return
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.reports_table_envelope),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    modifier = Modifier.weight(1.2f),
                )
                Text(
                    text = stringResource(R.string.reports_allocated),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.reports_spent),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = stringResource(R.string.reports_balance),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
            rows.forEach { balance: EnvelopeBalance ->
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                )
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1.2f), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(
                                    parseColorHex(balance.envelope.colorHex),
                                    RoundedCornerShape(2.dp),
                                ),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = balance.envelope.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = Money.format(balance.allocatedPaise),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Money.format(balance.spentPaise),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = Money.format(balance.balancePaise),
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = if (balance.isNegative) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}
