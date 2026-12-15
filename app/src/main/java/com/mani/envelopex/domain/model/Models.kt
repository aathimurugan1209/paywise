package com.mani.envelopex.domain.model

import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.Money
import kotlinx.serialization.Serializable

@Serializable
enum class ExpenseStatus { PENDING, CONFIRMED, CANCELLED }

@Serializable
enum class ExpenseSource { QR_UPI, MANUAL, CASH }

@Serializable
enum class RolloverRule { CARRY, MOVE_TO_SAVINGS, RESET }

data class Envelope(
    val id: String,
    val name: String,
    val icon: String,
    val colorHex: String,
    val monthlyLimitPaise: Long,
    val sortOrder: Int,
    val isActive: Boolean,
    /** When false (e.g. Savings, Rent/Bills) this envelope is left out of safe-to-spend. */
    val countsTowardDailySpend: Boolean = true,
)

data class MonthCycle(
    val id: String,
    val yearMonth: String,
    val salaryAmountPaise: Long,
    val creditDate: Int,
    val startedAt: Long,
)

data class EnvelopeAllocation(
    val id: String,
    val monthCycleId: String,
    val envelopeId: String,
    val allocatedAmountPaise: Long,
)

data class Expense(
    val id: String,
    val envelopeId: String,
    val monthCycleId: String,
    val amountPaise: Long,
    val payeeName: String,
    val payeeUpiId: String?,
    val note: String?,
    val timestamp: Long,
    val status: ExpenseStatus,
    val source: ExpenseSource,
    val upiTxnId: String? = null,
    val responseCode: String? = null,
    val createdAt: Long = timestamp,
)

data class Transfer(
    val id: String,
    val fromEnvelopeId: String,
    val toEnvelopeId: String,
    val monthCycleId: String,
    val amountPaise: Long,
    val timestamp: Long,
    val note: String? = null,
)

/**
 * An envelope plus this month's allocation, confirmed spending, and transfers.
 * [balancePaise] may be negative; the app never blocks spending.
 */
data class EnvelopeBalance(
    val envelope: Envelope,
    val allocatedPaise: Long,
    val spentPaise: Long,
    val transferredInPaise: Long,
    val transferredOutPaise: Long,
) {
    val balancePaise: Long
        get() = allocatedPaise + transferredInPaise - transferredOutPaise - spentPaise

    val usedFraction: Float
        get() = when {
            allocatedPaise > 0L -> (spentPaise.toFloat() / allocatedPaise.toFloat()).coerceIn(0f, 1f)
            spentPaise > 0L -> 1f
            else -> 0f
        }

    val usedPercent: Int
        get() = if (allocatedPaise > 0L) Money.percent(spentPaise, allocatedPaise) else if (spentPaise > 0L) 100 else 0

    val isNegative: Boolean get() = balancePaise < 0L
}

/**
 * Everything needed to render one salary month. Computed values are pure and
 * unit-testable; Room entities are mapped before they reach this type.
 */
data class MonthSnapshot(
    val cycle: MonthCycle,
    val envelopes: List<Envelope>,
    val allocations: List<EnvelopeAllocation>,
    val expenses: List<Expense>,
    val transfers: List<Transfer>,
    val referenceDate: java.time.LocalDate = DateUtils.today(),
) {
    private val allocationByEnvelope: Map<String, Long> =
        allocations.associate { it.envelopeId to it.allocatedAmountPaise }

    private val spentByEnvelope: Map<String, Long> =
        expenses.filter { it.status == ExpenseStatus.CONFIRMED }
            .groupBy { it.envelopeId }
            .mapValues { entry -> entry.value.sumOf { it.amountPaise } }

    private val transfersInByEnvelope: Map<String, Long> =
        transfers.groupBy { it.toEnvelopeId }
            .mapValues { entry -> entry.value.sumOf { it.amountPaise } }

    private val transfersOutByEnvelope: Map<String, Long> =
        transfers.groupBy { it.fromEnvelopeId }
            .mapValues { entry -> entry.value.sumOf { it.amountPaise } }

    val envelopeBalances: List<EnvelopeBalance> = envelopes.map { envelope ->
        EnvelopeBalance(
            envelope = envelope,
            allocatedPaise = allocationByEnvelope[envelope.id] ?: 0L,
            spentPaise = spentByEnvelope[envelope.id] ?: 0L,
            transferredInPaise = transfersInByEnvelope[envelope.id] ?: 0L,
            transferredOutPaise = transfersOutByEnvelope[envelope.id] ?: 0L,
        )
    }

    val activeEnvelopeBalances: List<EnvelopeBalance>
        get() = envelopeBalances.filter { it.envelope.isActive }

    val confirmedExpenses: List<Expense>
        get() = expenses.filter { it.status == ExpenseStatus.CONFIRMED }

    val pendingExpenses: List<Expense>
        get() = expenses.filter { it.status == ExpenseStatus.PENDING }

    val totalSpentPaise: Long = confirmedExpenses.sumOf { it.amountPaise }

    val totalAllocatedPaise: Long = allocations.sumOf { it.allocatedAmountPaise }

    val totalRemainingPaise: Long = cycle.salaryAmountPaise - totalSpentPaise

    val unallocatedPaise: Long = cycle.salaryAmountPaise - totalAllocatedPaise

    val daysLeft: Int = DateUtils.daysLeftInMonth(cycle.yearMonth, referenceDate)

    /** Active envelopes that count toward everyday spending (excludes Savings, Rent/Bills, etc.). */
    val spendableEnvelopeBalances: List<EnvelopeBalance>
        get() = activeEnvelopeBalances.filter { it.envelope.countsTowardDailySpend }

    val spendableBalancePaise: Long
        get() = spendableEnvelopeBalances.sumOf { it.balancePaise }

    /**
     * Safe to spend per day is derived only from the remaining balances of spendable
     * envelopes and rounded to a whole rupee.
     */
    val safeToSpendPerDayPaise: Long
        get() = if (daysLeft <= 0) {
            0L
        } else {
            Money.roundToRupee(spendableBalancePaise.coerceAtLeast(0L) / daysLeft)
        }

    val hasSpending: Boolean get() = totalSpentPaise > 0L

    fun balanceFor(envelopeId: String): EnvelopeBalance? =
        envelopeBalances.firstOrNull { it.envelope.id == envelopeId }

    fun expensesFor(envelopeId: String): List<Expense> =
        expenses.filter { it.envelopeId == envelopeId }

    fun transfersFor(envelopeId: String): List<Transfer> =
        transfers.filter { it.fromEnvelopeId == envelopeId || it.toEnvelopeId == envelopeId }

    fun envelopeName(envelopeId: String): String =
        envelopes.firstOrNull { it.id == envelopeId }?.name ?: ""

    fun latestExpenses(limit: Int): List<Expense> =
        expenses.sortedByDescending { it.timestamp }.take(limit)

    val dailySpentPaise: Map<Int, Long> by lazy {
        val zone = DateUtils.zone()
        val month = DateUtils.parseYearMonth(cycle.yearMonth)
        confirmedExpenses.groupBy {
            java.time.Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate().dayOfMonth
        }.mapValues { entry -> entry.value.sumOf { it.amountPaise } }
            .filterKeys { day -> month == null || day in 1..month.lengthOfMonth() }
    }
}

data class EnvelopeDraft(
    val name: String,
    val icon: String,
    val colorHex: String,
    val allocationPaise: Long,
    val countsTowardDailySpend: Boolean = true,
)

data class DashboardSummary(
    val salaryPaise: Long,
    val spentPaise: Long,
    val remainingPaise: Long,
    val allocatedPaise: Long,
    val unallocatedPaise: Long,
    val safePerDayPaise: Long,
    val daysLeft: Int,
    val pendingCount: Int,
    val envelopeBalances: List<EnvelopeBalance>,
    val allEnvelopes: List<Envelope>,
    val recentExpenses: List<Expense>,
    val cycle: MonthCycle,
)
