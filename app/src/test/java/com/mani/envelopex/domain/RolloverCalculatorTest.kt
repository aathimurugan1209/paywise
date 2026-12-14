package com.mani.envelopex.domain

import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.RolloverRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RolloverCalculatorTest {

    private fun envelope(id: Long, name: String, icon: String = "category") = Envelope(
        id = id,
        name = name,
        icon = icon,
        colorHex = "#0E7C66",
        monthlyLimitPaise = 0L,
        sortOrder = id.toInt(),
        isActive = true,
    )

    private fun balance(
        id: Long,
        name: String,
        allocated: Long,
        spent: Long,
        icon: String = "category",
    ): EnvelopeBalance = EnvelopeBalance(
        envelope = envelope(id, name, icon),
        allocatedPaise = allocated,
        spentPaise = spent,
        transferredInPaise = 0L,
        transferredOutPaise = 0L,
    )

    private val food = balance(1, "Food", 10_000, 7_000)
    private val travel = balance(2, "Travel", 5_000, 6_000)
    private val savings = balance(3, "Savings", 20_000, 0, icon = "savings")

    @Test
    fun carryKeepsPositiveAndNegativeBalances() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.CARRY,
            savingsEnvelopeId = 3L,
        )
        assertEquals(3_000L, plan.carryByEnvelope[1L])
        assertEquals(-1_000L, plan.carryByEnvelope[2L])
        assertEquals(20_000L, plan.carryByEnvelope[3L])
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun moveToSavingsSweepsPositiveNonSavingsLeftovers() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = 3L,
        )
        assertEquals(3_000L, plan.toSavingsPaise)
        assertEquals(-1_000L, plan.carryByEnvelope[2L])
        assertEquals(20_000L, plan.carryByEnvelope[3L])
        assertFalse(plan.carryByEnvelope.containsKey(1L))
    }

    @Test
    fun moveToSavingsWithoutSavingsEnvelopeCarriesEverything() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = null,
        )
        assertEquals(3_000L, plan.carryByEnvelope[1L])
        assertEquals(-1_000L, plan.carryByEnvelope[2L])
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun resetDropsEverything() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.RESET,
            savingsEnvelopeId = 3L,
        )
        assertTrue(plan.carryByEnvelope.isEmpty())
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun applyAddsRolloverOnTopOfThisMonthsSplit() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = 3L,
        )
        val applied = RolloverCalculator.apply(
            baseAllocations = mapOf(1L to 8_000L, 2L to 6_000L, 3L to 10_000L),
            plan = plan,
            savingsEnvelopeId = 3L,
        )
        assertEquals(8_000L, applied[1L])
        assertEquals(5_000L, applied[2L])
        assertEquals(33_000L, applied[3L])
    }

    @Test
    fun previewTotalIncludesCarryAndSavings() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = 3L,
        )
        assertEquals(22_000L, RolloverCalculator.previewTotal(plan))
    }
}
