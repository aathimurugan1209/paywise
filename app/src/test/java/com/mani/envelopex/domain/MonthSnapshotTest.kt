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
        id = "cycle-1",
        yearMonth = "2026-12",
        salaryAmountPaise = 200_000L,
        creditDate = 1,
        startedAt = 0L,
    )

    private fun envelope(
        id: String,
        name: String,
        icon: String = "category",
        counts: Boolean = true,
    ) = Envelope(
        id = id,
        name = name,
        icon = icon,
        colorHex = "#0E7C66",
        monthlyLimitPaise = 0L,
        sortOrder = id.hashCode(),
        isActive = true,
        countsTowardDailySpend = counts,
    )

    private fun allocation(envelopeId: String, amount: Long) = EnvelopeAllocation(
        id = "alloc-$envelopeId",
        monthCycleId = "cycle-1",
        envelopeId = envelopeId,
        allocatedAmountPaise = amount,
    )

    private fun expense(envelopeId: String, amount: Long) = Expense(
        id = "expense-$envelopeId",
        envelopeId = envelopeId,
        monthCycleId = "cycle-1",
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
                envelope("food", "Food", "restaurant", counts = true),
                envelope("travel", "Travel", "flight", counts = true),
                envelope("savings", "Savings", "savings", counts = false),
                envelope("rent", "Rent/Bills", "home", counts = false),
            ),
            allocations = listOf(
                allocation("food", 50_000L),
                allocation("travel", 20_000L),
                allocation("savings", 100_000L),
                allocation("rent", 80_000L),
            ),
            expenses = listOf(expense("food", 10_000L)),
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
                envelope("food", "Food", "restaurant", counts = true),
                envelope("savings", "Savings", "savings", counts = false),
            ),
            allocations = listOf(
                allocation("food", 10_000L),
                allocation("savings", 90_000L),
            ),
            expenses = listOf(expense("food", 15_000L)),
        )

        assertEquals(0L, snapshot.safeToSpendPerDayPaise)
    }
}
