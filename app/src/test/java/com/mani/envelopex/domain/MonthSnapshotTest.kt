package com.mani.envelopex.domain

import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeAllocation
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthCycle
import com.mani.envelopex.domain.model.MonthSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class MonthSnapshotTest {

    private val cycle = MonthCycle(
        id = 1L,
        yearMonth = "2026-12",
        salaryAmountPaise = 200_000L,
        creditDate = 1,
        startedAt = 0L,
    )

    private fun envelope(
        id: Long,
        name: String,
        icon: String = "category",
        counts: Boolean = true,
    ) = Envelope(
        id = id,
        name = name,
        icon = icon,
        colorHex = "#0E7C66",
        monthlyLimitPaise = 0L,
        sortOrder = id.toInt(),
        isActive = true,
        countsTowardDailySpend = counts,
    )

    private fun allocation(envelopeId: Long, amount: Long) = EnvelopeAllocation(
        id = envelopeId,
        monthCycleId = 1L,
        envelopeId = envelopeId,
        allocatedAmountPaise = amount,
    )

    private fun expense(envelopeId: Long, amount: Long) = Expense(
        id = envelopeId,
        envelopeId = envelopeId,
        monthCycleId = 1L,
        amountPaise = amount,
        payeeName = "Test",
        payeeUpiId = null,
        note = null,
        timestamp = 0L,
        status = ExpenseStatus.CONFIRMED,
        source = ExpenseSource.MANUAL,
    )

    private fun snapshot(
        envelopes: List<Envelope>,
        allocations: List<EnvelopeAllocation>,
        expenses: List<Expense>,
    ) = MonthSnapshot(
        cycle = cycle,
        envelopes = envelopes,
        allocations = allocations,
        expenses = expenses,
        transfers = emptyList(),
        referenceDate = LocalDate.of(2026, 12, 21), // 11 days left in December
    )

    @Test
    fun safeToSpendUsesOnlySpendableEnvelopes() {
        val snapshot = snapshot(
            envelopes = listOf(
                envelope(1, "Food", "restaurant", counts = true),
                envelope(2, "Travel", "flight", counts = true),
                envelope(3, "Savings", "savings", counts = false),
                envelope(4, "Rent/Bills", "home", counts = false),
            ),
            allocations = listOf(
                allocation(1, 50_000L),
                allocation(2, 20_000L),
                allocation(3, 100_000L),
                allocation(4, 80_000L),
            ),
            expenses = listOf(expense(1, 10_000L)),
        )

        // Food balance 40,000 + Travel balance 20,000 = 60,000 over 11 days.
        assertEquals(60_000L, snapshot.spendableBalancePaise)
        // 60,000 / 11 = 5,454 paise, which rounds to the nearest whole rupee (₹55 = 5,500 paise).
        assertEquals(5_500L, snapshot.safeToSpendPerDayPaise)
        assertEquals(0L, snapshot.safeToSpendPerDayPaise % 100L)
    }

    @Test
    fun safeToSpendIsZeroWhenSpendableEnvelopesAreOverspent() {
        val snapshot = snapshot(
            envelopes = listOf(
                envelope(1, "Food", "restaurant", counts = true),
                envelope(2, "Savings", "savings", counts = false),
            ),
            allocations = listOf(
                allocation(1, 10_000L),
                allocation(2, 90_000L),
            ),
            expenses = listOf(expense(1, 15_000L)),
        )

        assertEquals(0L, snapshot.safeToSpendPerDayPaise)
    }
}
