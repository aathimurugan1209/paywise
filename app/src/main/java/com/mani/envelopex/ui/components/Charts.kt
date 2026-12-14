package com.mani.envelopex.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mani.envelopex.R
import com.mani.envelopex.util.ChartMath
import com.mani.envelopex.util.ChartSlice
import com.mani.envelopex.util.DailyBar
import com.mani.envelopex.util.Money

@Composable
fun DonutChart(
    slices: List<ChartSlice>,
    centerLabel: String,
    centerValue: String,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 56f,
) {
    val progress by animateFloatAsState(
        targetValue = if (slices.isEmpty()) 0f else 1f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "donut",
    )
    val donutDescription = stringResource(R.string.cd_chart_donut)
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics {
                contentDescription = donutDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .padding(12.dp),
        ) {
            val stroke = strokeWidth.coerceAtMost(size.minDimension / 3.2f)
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = Color(0xFFBFC9C4).copy(alpha = 0.28f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt),
            )
            slices.forEach { slice ->
                drawArc(
                    color = Color(slice.colorArgb),
                    startAngle = slice.startAngle,
                    sweepAngle = slice.sweepAngle * progress,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Butt),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
fun DailyBarChart(
    bars: List<DailyBar>,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.primary,
    todayColor: Color = MaterialTheme.colorScheme.tertiary,
) {
    val maxAmount = bars.maxOfOrNull { it.amountPaise } ?: 0L
    val progress by animateFloatAsState(
        targetValue = if (maxAmount > 0L) 1f else 0f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "bars",
    )
    val barDescription = stringResource(R.string.cd_chart_bars)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = barDescription },
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = Money.formatCompact(maxAmount),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.reports_today),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.6f)),
        ) {
            val barCount = bars.size.coerceAtLeast(1)
            val gap = 2.5.dp.toPx()
            val horizontalInset = 10.dp.toPx()
            val bottomInset = 10.dp.toPx()
            val topInset = 10.dp.toPx()
            val available = size.width - horizontalInset * 2
            val barWidth = ((available - gap * (barCount - 1)) / barCount).coerceAtLeast(1f)
            val chartHeight = size.height - topInset - bottomInset
            bars.forEachIndexed { index, bar ->
                val left = horizontalInset + index * (barWidth + gap)
                val barHeight = chartHeight * bar.fraction * progress
                if (barHeight > 0f) {
                    drawRoundRect(
                        color = if (bar.isToday) todayColor else barColor.copy(alpha = 0.72f),
                        topLeft = Offset(left, size.height - bottomInset - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                    )
                } else {
                    drawRoundRect(
                        color = barColor.copy(alpha = 0.10f),
                        topLeft = Offset(left, size.height - bottomInset - 2.dp.toPx()),
                        size = Size(barWidth, 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val labels = chartDayLabels(bars.size)
            labels.forEach { day ->
                Text(
                    text = day.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun chartDayLabels(days: Int): List<Int> {
    if (days <= 1) return listOf(1)
    val candidates = listOf(1, 8, 15, 22, days).filter { it in 1..days }.distinct()
    return candidates
}

@Composable
fun DonutLegend(
    rows: List<Pair<ChartSlice, String>>,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { (slice, label) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Color(slice.colorArgb)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = Money.format(slice.value),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${(slice.fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun ChartEmpty(title: String, body: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
