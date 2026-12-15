package com.mani.envelopex.data.repository

import androidx.room.withTransaction
import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import com.mani.envelopex.data.toDomain
import com.mani.envelopex.data.toEntity
import com.mani.envelopex.domain.RolloverCalculator
import com.mani.envelopex.domain.model.DashboardSummary
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeDraft
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthCycle
import com.mani.envelopex.domain.model.MonthSnapshot
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.domain.model.Transfer
import com.mani.envelopex.util.DateUtils
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Single repository for every local data operation. It exposes cold flows built from
 * Room and suspending commands that run in transactions. No network, no money movement.
 */
class EnvelopeRepository(private val db: EnvelopeXDatabase) {

    // ---------------------------------------------------------------- observe

    fun observeLatestCycle(): Flow<MonthCycle?> =
        db.monthCycleDao().observeLatest().map { it?.toDomain() }

    fun observeAllCycles(): Flow<List<MonthCycle>> =
        db.monthCycleDao().observeAll().map { list -> list.map { it.toDomain() } }

    fun observeAllEnvelopes(): Flow<List<Envelope>> =
        db.envelopeDao().observeAll().map { list -> list.map { it.toDomain() } }

    fun observeActiveEnvelopes(): Flow<List<Envelope>> =
        db.envelopeDao().observeActive().map { list -> list.map { it.toDomain() } }

    fun observePendingExpenses(): Flow<List<Expense>> =
        db.expenseDao().observePending().map { list -> list.map { it.toDomain() } }

    fun observeSnapshot(cycleId: Long): Flow<MonthSnapshot?> = combine(
        db.monthCycleDao().observeById(cycleId),
        db.envelopeDao().observeAll(),
        db.allocationDao().observeForCycle(cycleId),
        db.expenseDao().observeForCycle(cycleId),
        db.transferDao().observeForCycle(cycleId),
    ) { cycle, envelopes, allocations, expenses, transfers ->
        cycle?.let {
            MonthSnapshot(
                cycle = it.toDomain(),
                envelopes = envelopes.map { entity -> entity.toDomain() },
                allocations = allocations.map { allocation -> allocation.toDomain() },
                expenses = expenses.map { expense -> expense.toDomain() },
                transfers = transfers.map { transfer -> transfer.toDomain() },
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCurrentSnapshot(): Flow<MonthSnapshot?> =
        observeLatestCycle().flatMapLatest { cycle ->
            if (cycle == null) flowOf(null) else observeSnapshot(cycle.id)
        }

    fun observeDashboard(): Flow<DashboardSummary?> =
        observeCurrentSnapshot().map { snapshot ->
            snapshot?.let {
                DashboardSummary(
                    salaryPaise = it.cycle.salaryAmountPaise,
                    spentPaise = it.totalSpentPaise,
                    remainingPaise = it.totalRemainingPaise,
                    allocatedPaise = it.totalAllocatedPaise,
                    unallocatedPaise = it.unallocatedPaise,
                    safePerDayPaise = it.safeToSpendPerDayPaise,
                    daysLeft = it.daysLeft,
                    pendingCount = it.pendingExpenses.size,
                    envelopeBalances = it.activeEnvelopeBalances,
                    allEnvelopes = it.envelopes,
                    recentExpenses = it.latestExpenses(6),
                    cycle = it.cycle,
                )
            }
        }

    // ---------------------------------------------------------------- reads

    suspend fun getSnapshot(cycleId: Long): MonthSnapshot? {
        val cycle = db.monthCycleDao().getById(cycleId) ?: return null
        return MonthSnapshot(
            cycle = cycle.toDomain(),
            envelopes = db.envelopeDao().getAll().map { it.toDomain() },
            allocations = db.allocationDao().getForCycle(cycleId).map { it.toDomain() },
            expenses = db.expenseDao().getForCycle(cycleId).map { it.toDomain() },
            transfers = db.transferDao().getForCycle(cycleId).map { it.toDomain() },
        )
    }

    suspend fun getCurrentSnapshot(): MonthSnapshot? {
        val cycle = db.monthCycleDao().getLatest() ?: return null
        return getSnapshot(cycle.id)
    }

    suspend fun getLatestCycle(): MonthCycle? =
        db.monthCycleDao().getLatest()?.toDomain()

    suspend fun getEnvelope(id: Long): Envelope? =
        db.envelopeDao().getById(id)?.toDomain()

    suspend fun getEnvelopeCount(): Int = db.envelopeDao().getAll().size

    // ---------------------------------------------------------------- onboarding

    /**
     * Creates the first salary cycle and its envelopes in one transaction. The sum of
     * draft allocations should equal [salaryPaise]; anything left is unallocated.
     */
    suspend fun createInitialMonth(
        salaryPaise: Long,
        creditDay: Int,
        yearMonth: String,
        drafts: List<EnvelopeDraft>,
        rolloverRule: RolloverRule,
    ): Long = db.withTransaction {
        require(salaryPaise > 0) { "Salary must be positive" }
        require(drafts.isNotEmpty()) { "At least one envelope is required" }
        val cycleId = db.monthCycleDao().insert(
            MonthCycleEntity(
                yearMonth = yearMonth,
                salaryAmount = salaryPaise,
                creditDate = creditDay.coerceIn(1, 31),
                startedAt = System.currentTimeMillis(),
            )
        )
        val allocations = mutableListOf<EnvelopeAllocationEntity>()
        drafts.forEachIndexed { index, draft ->
            val envelopeId = db.envelopeDao().insert(
                EnvelopeEntity(
                    name = draft.name,
                    icon = draft.icon,
                    colorHex = draft.colorHex,
                    monthlyLimit = draft.allocationPaise,
                    sortOrder = index,
                    isActive = true,
                    countsTowardDailySpend = draft.countsTowardDailySpend,
                )
            )
            if (draft.allocationPaise != 0L) {
                allocations += EnvelopeAllocationEntity(
                    monthCycleId = cycleId,
                    envelopeId = envelopeId,
                    allocatedAmount = draft.allocationPaise,
                )
            }
        }
        if (allocations.isNotEmpty()) db.allocationDao().insertAll(allocations)
        cycleId
    }

    // ---------------------------------------------------------------- cycles

    /**
     * Starts the next salary month. Base allocations are supplied by the setup UI;
     * rollover carry/savings adjustments are applied on top. Returns the new cycle id.
     */
    suspend fun startNewMonth(
        salaryPaise: Long,
        creditDay: Int,
        baseAllocations: Map<Long, Long>,
        rolloverRule: RolloverRule,
    ): Long = db.withTransaction {
        require(salaryPaise > 0) { "Salary must be positive" }
        val previous = getCurrentSnapshot()
        val latestCycle = previous?.cycle
        val todayKey = DateUtils.yearMonthKey()
        var target = when {
            latestCycle == null -> todayKey
            else -> maxOf(DateUtils.nextMonthKey(latestCycle.yearMonth), todayKey)
        }
        var guard = 0
        while (db.monthCycleDao().getByYearMonth(target) != null && guard < 60) {
            target = DateUtils.nextMonthKey(target)
            guard++
        }

        val savingsId = previous?.envelopes?.firstOrNull {
            it.icon == "savings" || it.name.equals("Savings", ignoreCase = true)
        }?.id
        val plan = previous?.let {
            RolloverCalculator.plan(it.envelopeBalances, rolloverRule, savingsId)
        }
        val finalAllocations = if (plan == null) {
            baseAllocations
        } else {
            RolloverCalculator.apply(baseAllocations, plan, savingsId)
        }

        val cycleId = db.monthCycleDao().insert(
            MonthCycleEntity(
                yearMonth = target,
                salaryAmount = salaryPaise,
                creditDate = creditDay.coerceIn(1, 31),
                startedAt = System.currentTimeMillis(),
            )
        )
        val allocationRows = finalAllocations
            .filterValues { it != 0L }
            .map { (envelopeId, amount) ->
                EnvelopeAllocationEntity(
                    monthCycleId = cycleId,
                    envelopeId = envelopeId,
                    allocatedAmount = amount,
                )
            }
        if (allocationRows.isNotEmpty()) db.allocationDao().insertAll(allocationRows)

        // Keep the envelope's suggested limit in sync with this month's allocation.
        finalAllocations.forEach { (envelopeId, amount) ->
            db.envelopeDao().getById(envelopeId)?.let { entity ->
                db.envelopeDao().update(entity.copy(monthlyLimit = amount))
            }
        }
        cycleId
    }

    suspend fun setAllocation(cycleId: Long, envelopeId: Long, amount: Long) {
        db.withTransaction {
            val updated = db.allocationDao().updateAmount(cycleId, envelopeId, amount)
            if (updated == 0) {
                db.allocationDao().insertAll(
                    listOf(
                        EnvelopeAllocationEntity(
                            monthCycleId = cycleId,
                            envelopeId = envelopeId,
                            allocatedAmount = amount,
                        )
                    )
                )
            }
        }
    }

    // ---------------------------------------------------------------- expenses

    suspend fun addExpense(
        envelopeId: Long,
        monthCycleId: Long,
        amountPaise: Long,
        payeeName: String,
        payeeUpiId: String?,
        note: String?,
        timestamp: Long,
        status: ExpenseStatus,
        source: ExpenseSource,
        upiTxnId: String? = null,
        responseCode: String? = null,
    ): Long {
        require(amountPaise > 0L) { "Expense amount must be positive" }
        require(db.envelopeDao().getById(envelopeId) != null) { "Envelope not found" }
        require(db.monthCycleDao().getById(monthCycleId) != null) { "Cycle not found" }
        return db.expenseDao().insert(
            ExpenseEntity(
                envelopeId = envelopeId,
                monthCycleId = monthCycleId,
                amount = amountPaise,
                payeeName = payeeName,
                payeeUpiId = payeeUpiId,
                note = note,
                timestamp = timestamp,
                status = status,
                source = source,
                upiTxnId = upiTxnId,
                responseCode = responseCode,
                createdAt = System.currentTimeMillis(),
            )
        )
    }

    suspend fun createPendingPayment(
        envelopeId: Long,
        monthCycleId: Long,
        amountPaise: Long,
        payeeName: String,
        payeeUpiId: String?,
        note: String?,
    ): Long = addExpense(
        envelopeId = envelopeId,
        monthCycleId = monthCycleId,
        amountPaise = amountPaise,
        payeeName = payeeName,
        payeeUpiId = payeeUpiId,
        note = note,
        timestamp = System.currentTimeMillis(),
        status = ExpenseStatus.PENDING,
        source = ExpenseSource.QR_UPI,
    )

    suspend fun updateExpenseStatus(
        expenseId: Long,
        status: ExpenseStatus,
        upiTxnId: String? = null,
        responseCode: String? = null,
    ) {
        db.expenseDao().updateStatus(expenseId, status.name, upiTxnId, responseCode)
    }

    suspend fun markPendingAsManuallyPaid(expenseId: Long) {
        val expense = db.expenseDao().getById(expenseId) ?: return
        db.expenseDao().update(
            expense.copy(
                status = ExpenseStatus.CONFIRMED,
                source = ExpenseSource.MANUAL,
            )
        )
    }

    suspend fun updateExpense(expense: Expense) {
        require(expense.amountPaise > 0L) { "Expense amount must be positive" }
        db.expenseDao().update(expense.toEntity())
    }

    suspend fun deleteExpense(expenseId: Long) {
        db.expenseDao().delete(expenseId)
    }

    suspend fun getExpense(expenseId: Long): Expense? =
        db.expenseDao().getById(expenseId)?.toDomain()

    // ---------------------------------------------------------------- envelopes

    suspend fun addEnvelope(
        name: String,
        icon: String,
        colorHex: String,
        monthlyLimitPaise: Long,
        initialAllocationPaise: Long = 0L,
        countsTowardDailySpend: Boolean = true,
    ): Long = db.withTransaction {
        val sortOrder = db.envelopeDao().maxSortOrder() + 1
        val id = db.envelopeDao().insert(
            EnvelopeEntity(
                name = name.trim(),
                icon = icon,
                colorHex = colorHex,
                monthlyLimit = monthlyLimitPaise,
                sortOrder = sortOrder,
                isActive = true,
                countsTowardDailySpend = countsTowardDailySpend,
            )
        )
        val cycleId = db.monthCycleDao().getLatest()?.id
        if (cycleId != null && initialAllocationPaise != 0L) {
            db.allocationDao().insertAll(
                listOf(
                    EnvelopeAllocationEntity(
                        monthCycleId = cycleId,
                        envelopeId = id,
                        allocatedAmount = initialAllocationPaise,
                    )
                )
            )
        }
        id
    }

    suspend fun updateEnvelope(
        envelopeId: Long,
        name: String,
        icon: String,
        colorHex: String,
        monthlyLimitPaise: Long,
        updateCurrentAllocation: Boolean,
        countsTowardDailySpend: Boolean,
    ) {
        db.withTransaction {
            val existing = db.envelopeDao().getById(envelopeId) ?: return@withTransaction
            db.envelopeDao().update(
                existing.copy(
                    name = name.trim(),
                    icon = icon,
                    colorHex = colorHex,
                    monthlyLimit = monthlyLimitPaise,
                    countsTowardDailySpend = countsTowardDailySpend,
                )
            )
            if (updateCurrentAllocation) {
                val cycleId = db.monthCycleDao().getLatest()?.id ?: return@withTransaction
                val updated = db.allocationDao().updateAmount(cycleId, envelopeId, monthlyLimitPaise)
                if (updated == 0) {
                    db.allocationDao().insertAll(
                        listOf(
                            EnvelopeAllocationEntity(
                                monthCycleId = cycleId,
                                envelopeId = envelopeId,
                                allocatedAmount = monthlyLimitPaise,
                            )
                        )
                    )
                }
            }
        }
    }

    /** Archives envelopes with history; hard-deletes empty ones. Returns true if archived. */
    suspend fun deleteEnvelope(envelopeId: Long): Boolean = db.withTransaction {
        val hasHistory = db.envelopeDao().expenseCount(envelopeId) > 0 ||
            db.envelopeDao().transferCount(envelopeId) > 0
        if (hasHistory) {
            db.envelopeDao().getById(envelopeId)?.let {
                db.envelopeDao().update(it.copy(isActive = false))
            }
            true
        } else {
            db.envelopeDao().hardDelete(envelopeId)
            false
        }
    }

    suspend fun setEnvelopeActive(envelopeId: Long, active: Boolean) {
        db.envelopeDao().getById(envelopeId)?.let {
            db.envelopeDao().update(it.copy(isActive = active))
        }
    }

    suspend fun reorderEnvelopes(orderedIds: List<Long>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                db.envelopeDao().getById(id)?.let {
                    db.envelopeDao().update(it.copy(sortOrder = index))
                }
            }
        }
    }

    // ---------------------------------------------------------------- transfers

    suspend fun moveMoney(
        fromEnvelopeId: Long,
        toEnvelopeId: Long,
        monthCycleId: Long,
        amountPaise: Long,
        note: String? = null,
    ): Long {
        require(fromEnvelopeId != toEnvelopeId) { "Choose two different envelopes" }
        require(amountPaise > 0L) { "Transfer amount must be positive" }
        return db.transferDao().insert(
            TransferEntity(
                fromEnvelopeId = fromEnvelopeId,
                toEnvelopeId = toEnvelopeId,
                monthCycleId = monthCycleId,
                amount = amountPaise,
                timestamp = System.currentTimeMillis(),
                note = note,
            )
        )
    }

    suspend fun deleteTransfer(transferId: Long) {
        db.transferDao().delete(transferId)
    }

    suspend fun getTransfer(transferId: Long): Transfer? =
        db.transferDao().getById(transferId)?.toDomain()

    // ---------------------------------------------------------------- danger zone

    suspend fun deleteAllData() {
        db.withTransaction {
            db.transferDao().clear()
            db.expenseDao().clear()
            db.allocationDao().clear()
            db.monthCycleDao().clear()
            db.envelopeDao().clear()
        }
    }

    suspend fun rawCounts(): Triple<Int, Int, Int> {
        val envelopes = db.envelopeDao().getAll().size
        val expenses = db.expenseDao().getAll().size
        val cycles = db.monthCycleDao().getAll().size
        return Triple(envelopes, expenses, cycles)
    }
}
