package com.mani.envelopex.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun formatsIndianGrouping() {
        assertEquals("₹0", Money.format(0))
        assertEquals("₹1", Money.format(100))
        assertEquals("₹999", Money.format(99_900))
        assertEquals("₹1,000", Money.format(100_000))
        assertEquals("₹12,345", Money.format(1_234_500))
        assertEquals("₹1,25,000", Money.format(12_500_000))
        assertEquals("₹1,23,45,67,890", Money.format(123_456_789_000L))
    }

    @Test
    fun showsNegativeBalancesWithMinusBeforeSymbol() {
        assertEquals("-₹450", Money.format(-45_000))
        assertEquals("-₹1,25,000.50", Money.format(-12_500_050))
    }

    @Test
    fun includesPaiseOnlyWhenPresent() {
        assertEquals("₹10", Money.format(1_000))
        assertEquals("₹10.05", Money.format(1_005))
        assertEquals("₹10.50", Money.format(1_050))
        assertEquals("₹10.00", Money.formatWithPaise(1_000))
    }

    @Test
    fun parsesCommonInputShapes() {
        assertEquals(12_500_000L, Money.parseToPaise("1,25,000"))
        assertEquals(125_050L, Money.parseToPaise("₹1,250.50"))
        assertEquals(125_000L, Money.parseToPaise("1250"))
        assertEquals(125_000L, Money.parseToPaise(" 1250 "))
        assertEquals(125_000L, Money.parseToPaise("INR 1250"))
        assertEquals(-45_000L, Money.parseToPaise("-450"))
    }

    @Test
    fun rejectsMalformedInput() {
        assertNull(Money.parseToPaise(null))
        assertNull(Money.parseToPaise(""))
        assertNull(Money.parseToPaise("abc"))
        assertNull(Money.parseToPaise("1.234"))
        assertNull(Money.parseToPaise("12,34,56,78,90,12,345"))
    }

    @Test
    fun sanitizesWhileTyping() {
        assertEquals("1250", Money.sanitizeInput("1a2b5c0"))
        assertEquals("12.50", Money.sanitizeInput("12.509"))
        assertEquals("12.56", Money.sanitizeInput("12.5.6"))
        assertEquals("0.", Money.sanitizeInput("0."))
        assertEquals("", Money.sanitizeInput("abc"))
    }

    @Test
    fun plainDecimalHasNoGrouping() {
        assertEquals("125000", Money.toPlainDecimal(12_500_000))
        assertEquals("125000.50", Money.toPlainDecimal(12_500_050))
        assertEquals("-450.05", Money.toPlainDecimal(-45_005))
    }

    @Test
    fun compactFormattingUsesIndianUnits() {
        assertEquals("₹950", Money.formatCompact(95_000))
        assertEquals("₹1.2k", Money.formatCompact(120_000))
        assertEquals("₹1.2L", Money.formatCompact(12_000_000))
        assertEquals("₹1.1Cr", Money.formatCompact(1_100_000_000))
    }

    @Test
    fun roundsToNearestWholeRupee() {
        assertEquals(311_800L, Money.roundToRupee(311_764))
        assertEquals(311_700L, Money.roundToRupee(311_749))
        assertEquals(311_800L, Money.roundToRupee(311_750))
        assertEquals(0L, Money.roundToRupee(49))
        assertEquals(100L, Money.roundToRupee(50))
        assertEquals(0L, Money.roundToRupee(0))
    }

    @Test
    fun percentRoundsDownAndClamps() {
        assertEquals(50, Money.percent(500, 1_000))
        assertEquals(0, Money.percent(0, 1_000))
        assertEquals(0, Money.percent(500, 0))
        assertEquals(100, Money.percent(1_000, 1_000))
    }
}
