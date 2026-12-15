package com.mani.envelopex.domain

import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeBalance
import com.mani.envelopex.domain.model.RolloverRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RolloverCalculatorTest {

    private fun envelope(id: String, name: String, icon: String = "category") = Envelope(
        id = id,
        name = name,
        icon = icon,
        colorHex = "#0E7C66",
        monthlyLimitPaise = 0L,
        sortOrder = id.hashCode(),
        isActive = true,
    )

    private fun balance(
        id: String,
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

    private val food = balance("food", "Food", 10_000, 7_000)
    private val travel = balance("travel", "Travel", 5_000, 6_000)
    private val savings = balance("savings", "Savings", 20_000, 0, icon = "savings")

    @Test
    fun carryKeepsPositiveAndNegativeBalances() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.CARRY,
            savingsEnvelopeId = "savings",
        )
        assertEquals(3_000L, plan.carryByEnvelope["food"])
        assertEquals(-1_000L, plan.carryByEnvelope["travel"])
        assertEquals(20_000L, plan.carryByEnvelope["savings"])
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun moveToSavingsSweepsPositiveNonSavingsLeftovers() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = "savings",
        )
        assertEquals(3_000L, plan.toSavingsPaise)
        assertEquals(-1_000L, plan.carryByEnvelope["travel"])
        assertEquals(20_000L, plan.carryByEnvelope["savings"])
        assertFalse(plan.carryByEnvelope.containsKey("food"))
    }

    @Test
    fun moveToSavingsWithoutSavingsEnvelopeCarriesEverything() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = null,
        )
        assertEquals(3_000L, plan.carryByEnvelope["food"])
        assertEquals(-1_000L, plan.carryByEnvelope["travel"])
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun resetDropsEverything() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.RESET,
            savingsEnvelopeId = "savings",
        )
        assertTrue(plan.carryByEnvelope.isEmpty())
        assertEquals(0L, plan.toSavingsPaise)
    }

    @Test
    fun applyAddsRolloverOnTopOfThisMonthsSplit() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = "savings",
        )
        val applied = RolloverCalculator.apply(
            baseAllocations = mapOf("food" to 8_000L, "travel" to 6_000L, "savings" to 10_000L),
            plan = plan,
            savingsEnvelopeId = "savings",
        )
        assertEquals(8_000L, applied["food"])
        assertEquals(5_000L, applied["travel"])
        assertEquals(33_000L, applied["savings"])
    }

    @Test
    fun previewTotalIncludesCarryAndSavings() {
        val plan = RolloverCalculator.plan(
            previous = listOf(food, travel, savings),
            rule = RolloverRule.MOVE_TO_SAVINGS,
            savingsEnvelopeId = "savings",
        )
        assertEquals(22_000L, RolloverCalculator.previewTotal(plan))
    }
}
