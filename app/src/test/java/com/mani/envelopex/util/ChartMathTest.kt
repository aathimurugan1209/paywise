package com.mani.envelopex.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartMathTest {

    @Test
    fun donutSlicesCoverAFullCircle() {
        val slices = ChartMath.donutSlices(
            listOf(
                Triple("Food", 6_000L, 0xFF0E7C66.toInt()),
                Triple("Travel", 3_000L, 0xFFEF6C4D.toInt()),
                Triple("Savings", 1_000L, 0xFF3F7EA6.toInt()),
            )
        )
        assertEquals(3, slices.size)
        assertEquals(-90f, slices.first().startAngle, 0.001f)
        assertEquals(0.6f, slices[0].fraction, 0.001f)
        assertEquals(216f, slices[0].sweepAngle, 0.001f)
        assertEquals(0.3f, slices[1].fraction, 0.001f)
        assertEquals(1_000L, slices[2].value)
        assertEquals(360f, slices.sumOf { it.sweepAngle.toDouble() }.toFloat(), 0.01f)
    }

    @Test
    fun donutIgnoresZeroValuesAndEmptyTotals() {
        assertTrue(ChartMath.donutSlices(emptyList()).isEmpty())
        val slices = ChartMath.donutSlices(
            listOf(
                Triple("Empty", 0L, 0),
                Triple("Food", 1_000L, 0),
            )
        )
        assertEquals(1, slices.size)
        assertEquals("Food", slices.first().label)
        assertEquals(360f, slices.first().sweepAngle, 0.001f)
    }

    @Test
    fun dailyBarsFillEveryDayAndClampVisibility() {
        val bars = ChartMath.dailyBars(
            dailySpent = mapOf(1 to 5_000L, 15 to 10_000L),
            daysInMonth = 30,
            todayDay = 15,
        )
        assertEquals(30, bars.size)
        assertEquals(1, bars.first().day)
        assertEquals(30, bars.last().day)
        assertEquals(0.5f, bars[0].fraction, 0.001f)
        assertEquals(1f, bars[14].fraction, 0.001f)
        assertTrue(bars[14].isToday)
        assertFalse(bars[0].isToday)
        assertEquals(0f, bars[1].fraction, 0.001f)
    }

    @Test
    fun dailyBarsHandleAnEmptyMonth() {
        val bars = ChartMath.dailyBars(
            dailySpent = emptyMap(),
            daysInMonth = 0,
            todayDay = 0,
        )
        assertEquals(1, bars.size)
        assertEquals(0f, bars.first().fraction, 0.001f)
    }
}
