package com.mani.envelopex.util

import kotlin.math.max

data class ChartSlice(
    val label: String,
    val value: Long,
    val colorArgb: Int,
    val fraction: Float,
    val startAngle: Float,
    val sweepAngle: Float,
)

data class DailyBar(
    val day: Int,
    val amountPaise: Long,
    val fraction: Float,
    val isToday: Boolean,
)

/**
 * Pure geometry for the custom Compose charts. Keeping the math here makes the
 * report visualisations testable without an Android runtime.
 */
object ChartMath {

    fun donutSlices(
        values: List<Triple<String, Long, Int>>,
        total: Long = values.sumOf { it.second },
    ): List<ChartSlice> {
        if (total <= 0L) return emptyList()
        var cursor = -90f
        return values.filter { it.second > 0L }.map { (label, value, color) ->
            val fraction = value.toFloat() / total.toFloat()
            val sweep = fraction * 360f
            val slice = ChartSlice(
                label = label,
                value = value,
                colorArgb = color,
                fraction = fraction,
                startAngle = cursor,
                sweepAngle = sweep,
            )
            cursor += sweep
            slice
        }
    }

    fun dailyBars(
        dailySpent: Map<Int, Long>,
        daysInMonth: Int,
        todayDay: Int,
        minVisibleFraction: Float = 0.015f,
    ): List<DailyBar> {
        val safeDays = max(1, daysInMonth)
        val maxAmount = dailySpent.values.maxOrNull() ?: 0L
        return (1..safeDays).map { day ->
            val amount = dailySpent[day] ?: 0L
            val raw = if (maxAmount > 0L) amount.toFloat() / maxAmount.toFloat() else 0f
            DailyBar(
                day = day,
                amountPaise = amount,
                fraction = if (amount > 0L) raw.coerceAtLeast(minVisibleFraction) else 0f,
                isToday = day == todayDay,
            )
        }
    }

    fun safeMax(values: Collection<Long>): Long = values.maxOrNull()?.coerceAtLeast(0L) ?: 0L

    fun shareOf(part: Long, total: Long): Float =
        if (total <= 0L) 0f else (part.toFloat() / total.toFloat()).coerceIn(0f, 1f)
}
