package com.mani.envelopex.data.repository

import androidx.room.withTransaction
import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import com.mani.envelopex.data.sync.SyncTrigger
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
import com.mani.envelopex.util.newUuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Single repository for every local data operation. Room is the source of truth. Every
 * mutation stamps updatedAt and asks the sync trigger to schedule a durable WorkManager
 * upload; payment events use an expedited job. Local reads hide soft-deleted records.
 */
class EnvelopeRepository(
    private val db: EnvelopeXDatabase,
    private val syncTrigger: SyncTrigger = SyncTrigger.None,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {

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

    fun observeSnapshot(cycleId: String): Flow<MonthSnapshot?> = combine(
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

    suspend fun getSnapshot(cycleId: String): MonthSnapshot? {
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

    suspend fun getEnvelope(id: String): Envelope? =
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
    ): String {
        require(salaryPaise > 0) { "Salary must be positive" }
        require(drafts.isNotEmpty()) { "At least one envelope is required" }
        val now = clock()
        val cycleId = db.withTransaction {
            // yearMonth is unique in Room across tombstones too. After "delete all data"
            // (soft deletes) onboarding may reuse the same month, so resurrect the
            // tombstoned cycle row instead of inserting a conflicting UUID.
            val existingCycle = db.monthCycleDao().getByYearMonthIncludingDeleted(yearMonth)
            val cycle = MonthCycleEntity(
                id = existingCycle?.id ?: newUuid(),
                yearMonth = yearMonth,
                salaryAmount = salaryPaise,
                creditDate = creditDay.coerceIn(1, 31),
                startedAt = now,
                updatedAt = now,
                isDeleted = false,
            )
            if (existingCycle == null) {
                db.monthCycleDao().insert(cycle)
            } else {
                db.monthCycleDao().upsert(cycle)
            }
            val allocations = mutableListOf<EnvelopeAllocationEntity>()
            drafts.forEachIndexed { index, draft ->
                val envelopeId = newUuid()
                db.envelopeDao().insert(
                    EnvelopeEntity(
                        id = envelopeId,
                        name = draft.name,
                        icon = draft.icon,
                        colorHex = draft.colorHex,
                        monthlyLimit = draft.allocationPaise,
                        sortOrder = index,
                        isActive = true,
                        countsTowardDailySpend = draft.countsTowardDailySpend,
                        updatedAt = now,
                        isDeleted = false,
                    )
                )
                if (draft.allocationPaise != 0L) {
                    allocations += EnvelopeAllocationEntity(
                        id = newUuid(),
                        monthCycleId = cycle.id,
                        envelopeId = envelopeId,
                        allocatedAmount = draft.allocationPaise,
                        updatedAt = now,
                        isDeleted = false,
                    )
                }
            }
            if (allocations.isNotEmpty()) db.allocationDao().insertAll(allocations)
            cycle.id
        }
        syncTrigger.requestSync()
        return cycleId
    }

    // ---------------------------------------------------------------- cycles

    /**
     * Starts the next salary month. Base allocations are supplied by the setup UI;
     * rollover carry/savings adjustments are applied on top. Returns the new cycle id.
     */
    suspend fun startNewMonth(
        salaryPaise: Long,
        creditDay: Int,
        baseAllocations: Map<String, Long>,
        rolloverRule: RolloverRule,
    ): String {
        require(salaryPaise > 0) { "Salary must be positive" }
        val now = clock()
        val cycleId = db.withTransaction {
            val previous = getCurrentSnapshot()
            val latestCycle = previous?.cycle
            val todayKey = DateUtils.yearMonthKey()
            var target = when {
                latestCycle == null -> todayKey
                else -> maxOf(DateUtils.nextMonthKey(latestCycle.yearMonth), todayKey)
            }
            var guard = 0
            // Include soft-deleted cycles: the unique yearMonth index still covers them.
            while (db.monthCycleDao().getByYearMonthIncludingDeleted(target) != null && guard < 60) {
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

            val cycle = MonthCycleEntity(
                id = newUuid(),
                yearMonth = target,
                salaryAmount = salaryPaise,
                creditDate = creditDay.coerceIn(1, 31),
                startedAt = now,
                updatedAt = now,
                isDeleted = false,
            )
            db.monthCycleDao().insert(cycle)
            val allocationRows = finalAllocations
                .filterValues { it != 0L }
                .map { (envelopeId, amount) ->
                    EnvelopeAllocationEntity(
                        id = newUuid(),
                        monthCycleId = cycle.id,
                        envelopeId = envelopeId,
                        allocatedAmount = amount,
                        updatedAt = now,
                        isDeleted = false,
                    )
                }
            if (allocationRows.isNotEmpty()) db.allocationDao().insertAll(allocationRows)

            // Keep the envelope's suggested limit in sync with this month's allocation.
            finalAllocations.forEach { (envelopeId, amount) ->
                db.envelopeDao().getById(envelopeId)?.let { entity ->
                    db.envelopeDao().update(
                        entity.copy(monthlyLimit = amount, updatedAt = now)
                    )
                }
            }
            cycle.id
        }
        syncTrigger.requestSync()
        return cycleId
    }

    suspend fun setAllocation(cycleId: String, envelopeId: String, amount: Long) {
        val now = clock()
        db.withTransaction {
            val existing = db.allocationDao()
                .getByCycleAndEnvelopeIncludingDeleted(cycleId, envelopeId)
            if (existing != null) {
                db.allocationDao().upsertAll(
                    listOf(
                        existing.copy(
                            allocatedAmount = amount,
                            updatedAt = now,
                            isDeleted = false,
                        )
                    )
                )
            } else {
                db.allocationDao().insertAll(
                    listOf(
                        EnvelopeAllocationEntity(
                            id = newUuid(),
                            monthCycleId = cycleId,
                            envelopeId = envelopeId,
                            allocatedAmount = amount,
                            updatedAt = now,
                            isDeleted = false,
                        )
                    )
                )
            }
        }
        syncTrigger.requestSync()
    }

    // ---------------------------------------------------------------- expenses

    suspend fun addExpense(
        envelopeId: String,
        monthCycleId: String,
        amountPaise: Long,
        payeeName: String,
        payeeUpiId: String?,
        note: String?,
        timestamp: Long,
        status: ExpenseStatus,
        source: ExpenseSource,
        upiTxnId: String? = null,
        responseCode: String? = null,
    ): String {
        require(amountPaise > 0L) { "Expense amount must be positive" }
        require(db.envelopeDao().getById(envelopeId) != null) { "Envelope not found" }
        require(db.monthCycleDao().getById(monthCycleId) != null) { "Cycle not found" }
        val now = clock()
        val id = newUuid()
        db.expenseDao().insert(
            ExpenseEntity(
                id = id,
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
                createdAt = now,
                updatedAt = now,
                isDeleted = false,
            )
        )
        if (status == ExpenseStatus.PENDING) {
            syncTrigger.requestExpeditedSync()
        } else {
            syncTrigger.requestSync()
        }
        return id
    }

    suspend fun createPendingPayment(
        envelopeId: String,
        monthCycleId: String,
        amountPaise: Long,
        payeeName: String,
        payeeUpiId: String?,
        note: String?,
    ): String = addExpense(
        envelopeId = envelopeId,
        monthCycleId = monthCycleId,
        amountPaise = amountPaise,
        payeeName = payeeName,
        payeeUpiId = payeeUpiId,
        note = note,
        timestamp = clock(),
        status = ExpenseStatus.PENDING,
        source = ExpenseSource.QR_UPI,
    )

    suspend fun updateExpenseStatus(
        expenseId: String,
        status: ExpenseStatus,
        upiTxnId: String? = null,
        responseCode: String? = null,
    ) {
        db.expenseDao().updateStatus(
            id = expenseId,
            status = status.name,
            txnId = upiTxnId,
            responseCode = responseCode,
            updatedAt = clock(),
        )
        syncTrigger.requestExpeditedSync()
    }

    suspend fun markPendingAsManuallyPaid(expenseId: String) {
        val expense = db.expenseDao().getById(expenseId) ?: return
        db.expenseDao().update(
            expense.copy(
                status = ExpenseStatus.CONFIRMED,
                source = ExpenseSource.MANUAL,
                updatedAt = clock(),
            )
        )
        syncTrigger.requestExpeditedSync()
    }

    suspend fun updateExpense(expense: Expense) {
        require(expense.amountPaise > 0L) { "Expense amount must be positive" }
        val entity = expense.toEntity().copy(
            updatedAt = clock(),
            isDeleted = false,
        )
        db.expenseDao().update(entity)
        syncTrigger.requestExpeditedSync()
    }

    suspend fun deleteExpense(expenseId: String) {
        db.expenseDao().softDelete(expenseId, clock())
        syncTrigger.requestExpeditedSync()
    }

    suspend fun getExpense(expenseId: String): Expense? =
        db.expenseDao().getById(expenseId)?.toDomain()

    // ---------------------------------------------------------------- envelopes

    suspend fun addEnvelope(
        name: String,
        icon: String,
        colorHex: String,
        monthlyLimitPaise: Long,
        initialAllocationPaise: Long = 0L,
        countsTowardDailySpend: Boolean = true,
    ): String {
        val now = clock()
        val id = db.withTransaction {
            val sortOrder = db.envelopeDao().maxSortOrder() + 1
            val envelopeId = newUuid()
            db.envelopeDao().insert(
                EnvelopeEntity(
                    id = envelopeId,
                    name = name.trim(),
                    icon = icon,
                    colorHex = colorHex,
                    monthlyLimit = monthlyLimitPaise,
                    sortOrder = sortOrder,
                    isActive = true,
                    countsTowardDailySpend = countsTowardDailySpend,
                    updatedAt = now,
                    isDeleted = false,
                )
            )
            val cycleId = db.monthCycleDao().getLatest()?.id
            if (cycleId != null && initialAllocationPaise != 0L) {
                db.allocationDao().insertAll(
                    listOf(
                        EnvelopeAllocationEntity(
                            id = newUuid(),
                            monthCycleId = cycleId,
                            envelopeId = envelopeId,
                            allocatedAmount = initialAllocationPaise,
                            updatedAt = now,
                            isDeleted = false,
                        )
                    )
                )
            }
            envelopeId
        }
        syncTrigger.requestSync()
        return id
    }

    suspend fun updateEnvelope(
        envelopeId: String,
        name: String,
        icon: String,
        colorHex: String,
        monthlyLimitPaise: Long,
        updateCurrentAllocation: Boolean,
        countsTowardDailySpend: Boolean,
    ) {
        val now = clock()
        db.withTransaction {
            val existing = db.envelopeDao().getById(envelopeId) ?: return@withTransaction
            db.envelopeDao().update(
                existing.copy(
                    name = name.trim(),
                    icon = icon,
                    colorHex = colorHex,
                    monthlyLimit = monthlyLimitPaise,
                    countsTowardDailySpend = countsTowardDailySpend,
                    updatedAt = now,
                )
            )
            if (updateCurrentAllocation) {
                val cycleId = db.monthCycleDao().getLatest()?.id ?: return@withTransaction
                val existingAllocation = db.allocationDao()
                    .getByCycleAndEnvelopeIncludingDeleted(cycleId, envelopeId)
                if (existingAllocation != null) {
                    db.allocationDao().upsertAll(
                        listOf(
                            existingAllocation.copy(
                                allocatedAmount = monthlyLimitPaise,
                                updatedAt = now,
                                isDeleted = false,
                            )
                        )
                    )
                } else {
                    db.allocationDao().insertAll(
                        listOf(
                            EnvelopeAllocationEntity(
                                id = newUuid(),
                                monthCycleId = cycleId,
                                envelopeId = envelopeId,
                                allocatedAmount = monthlyLimitPaise,
                                updatedAt = now,
                                isDeleted = false,
                            )
                        )
                    )
                }
            }
        }
        syncTrigger.requestSync()
    }

    /** Archives envelopes with history; soft-deletes empty ones. Returns true if archived. */
    suspend fun deleteEnvelope(envelopeId: String): Boolean {
        val now = clock()
        val archived = db.withTransaction {
            val hasHistory = db.envelopeDao().expenseCount(envelopeId) > 0 ||
                db.envelopeDao().transferCount(envelopeId) > 0
            val existing = db.envelopeDao().getById(envelopeId) ?: return@withTransaction false
            if (hasHistory) {
                db.envelopeDao().update(existing.copy(isActive = false, updatedAt = now))
                true
            } else {
                db.envelopeDao().update(
                    existing.copy(isActive = false, isDeleted = true, updatedAt = now)
                )
                false
            }
        }
        syncTrigger.requestSync()
        return archived
    }

    suspend fun setEnvelopeActive(envelopeId: String, active: Boolean) {
        val now = clock()
        db.envelopeDao().getById(envelopeId)?.let {
            db.envelopeDao().update(it.copy(isActive = active, updatedAt = now))
        }
        syncTrigger.requestSync()
    }

    suspend fun reorderEnvelopes(orderedIds: List<String>) {
        val now = clock()
        db.withTransaction {
            orderedIds.forEachIndexed { index, id ->
                db.envelopeDao().getById(id)?.let {
                    db.envelopeDao().update(it.copy(sortOrder = index, updatedAt = now))
                }
            }
        }
        syncTrigger.requestSync()
    }

    // ---------------------------------------------------------------- transfers

    suspend fun moveMoney(
        fromEnvelopeId: String,
        toEnvelopeId: String,
        monthCycleId: String,
        amountPaise: Long,
        note: String? = null,
    ): String {
        require(fromEnvelopeId != toEnvelopeId) { "Choose two different envelopes" }
        require(amountPaise > 0L) { "Transfer amount must be positive" }
        val now = clock()
        val id = newUuid()
        db.transferDao().insert(
            TransferEntity(
                id = id,
                fromEnvelopeId = fromEnvelopeId,
                toEnvelopeId = toEnvelopeId,
                monthCycleId = monthCycleId,
                amount = amountPaise,
                timestamp = now,
                note = note,
                updatedAt = now,
                isDeleted = false,
            )
        )
        syncTrigger.requestSync()
        return id
    }

    suspend fun deleteTransfer(transferId: String) {
        db.transferDao().softDelete(transferId, clock())
        syncTrigger.requestSync()
    }

    suspend fun getTransfer(transferId: String): Transfer? =
        db.transferDao().getById(transferId)?.toDomain()

    // ---------------------------------------------------------------- danger zone

    /**
     * Soft-deletes every record as tombstones so signed-in users propagate the wipe to
     * their other devices; local queries immediately hide all of it (showing onboarding).
     */
    suspend fun deleteAllData() {
        val now = clock()
        db.withTransaction {
            db.transferDao().getAllIncludingDeleted().forEach { transfer ->
                if (!transfer.isDeleted) {
                    db.transferDao().upsertAll(
                        listOf(transfer.copy(isDeleted = true, updatedAt = now))
                    )
                }
            }
            db.expenseDao().getAllIncludingDeleted().forEach { expense ->
                if (!expense.isDeleted) {
                    db.expenseDao().upsertAll(
                        listOf(expense.copy(isDeleted = true, updatedAt = now))
                    )
                }
            }
            db.allocationDao().getAllIncludingDeleted().forEach { allocation ->
                if (!allocation.isDeleted) {
                    db.allocationDao().upsertAll(
                        listOf(allocation.copy(isDeleted = true, updatedAt = now))
                    )
                }
            }
            db.monthCycleDao().getAllIncludingDeleted().forEach { cycle ->
                if (!cycle.isDeleted) {
                    db.monthCycleDao().upsertAll(
                        listOf(cycle.copy(isDeleted = true, updatedAt = now))
                    )
                }
            }
            db.envelopeDao().getAllIncludingDeleted().forEach { envelope ->
                if (!envelope.isDeleted) {
                    db.envelopeDao().upsertAll(
                        listOf(
                            envelope.copy(
                                isActive = false,
                                isDeleted = true,
                                updatedAt = now,
                            )
                        )
                    )
                }
            }
        }
        syncTrigger.requestSync()
    }

    suspend fun rawCounts(): Triple<Int, Int, Int> {
        val envelopes = db.envelopeDao().getAll().size
        val expenses = db.expenseDao().getAll().size
        val cycles = db.monthCycleDao().getAll().size
        return Triple(envelopes, expenses, cycles)
    }
}
