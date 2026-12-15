package com.mani.envelopex.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented Room checks. Requires a device or emulator:
 * `./gradlew connectedDebugAndroidTest`.
 */
@RunWith(AndroidJUnit4::class)
class EnvelopeDaoTest {

    private lateinit var db: EnvelopeXDatabase
    private lateinit var envelopes: EnvelopeDao
    private lateinit var cycles: MonthCycleDao
    private lateinit var allocations: AllocationDao
    private lateinit var expenses: ExpenseDao
    private lateinit var transfers: TransferDao

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, EnvelopeXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        envelopes = db.envelopeDao()
        cycles = db.monthCycleDao()
        allocations = db.allocationDao()
        expenses = db.expenseDao()
        transfers = db.transferDao()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun confirmedTotalCountsOnlyConfirmedExpenses() = runBlocking {
        val envelopeId = "env-food"
        envelopes.insert(
            EnvelopeEntity(
                id = envelopeId,
                name = "Food",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 10_000,
                sortOrder = 0,
            )
        )
        val cycleId = "cycle-1"
        cycles.insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2026-12",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        expenses.insert(expense(envelopeId, cycleId, 4_000, ExpenseStatus.CONFIRMED))
        expenses.insert(expense(envelopeId, cycleId, 1_500, ExpenseStatus.PENDING))
        expenses.insert(expense(envelopeId, cycleId, 900, ExpenseStatus.CANCELLED))

        assertEquals(4_000L, expenses.confirmedTotal(cycleId, envelopeId))
        assertEquals(1, expenses.observePending().first().size)
    }

    @Test
    fun pendingExpenseCanBeConfirmedThroughStatusUpdate() = runBlocking {
        val envelopeId = "env-travel"
        envelopes.insert(
            EnvelopeEntity(
                id = envelopeId,
                name = "Travel",
                icon = "commute",
                colorHex = "#3F7EA6",
                monthlyLimit = 5_000,
                sortOrder = 1,
            )
        )
        val cycleId = "cycle-2"
        cycles.insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2027-01",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        val expenseId = "expense-1"
        expenses.insert(
            expense(envelopeId, cycleId, 2_500, ExpenseStatus.PENDING).copy(id = expenseId)
        )

        expenses.updateStatus(expenseId, ExpenseStatus.CONFIRMED.name, "txn-1", "SUCCESS", 200L)

        val stored = expenses.getById(expenseId)
        assertEquals(ExpenseStatus.CONFIRMED, stored?.status)
        assertEquals("txn-1", stored?.upiTxnId)
        assertEquals(200L, stored?.updatedAt)
        assertEquals(2_500L, expenses.confirmedTotal(cycleId, envelopeId))
        assertTrue(expenses.observePending().first().isEmpty())
    }

    @Test
    fun softDeletedExpenseIsHiddenFromReadsButVisibleIncludingDeleted() = runBlocking {
        val envelopeId = "env-soft"
        envelopes.insert(
            EnvelopeEntity(
                id = envelopeId,
                name = "Soft",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 10_000,
                sortOrder = 0,
            )
        )
        val cycleId = "cycle-soft"
        cycles.insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2027-04",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        val expenseId = "expense-soft"
        expenses.insert(
            expense(envelopeId, cycleId, 2_500, ExpenseStatus.CONFIRMED).copy(id = expenseId)
        )

        expenses.softDelete(expenseId, 500L)

        assertEquals(null, expenses.getById(expenseId))
        assertTrue(expenses.observeAll().first().isEmpty())
        val tombstone = expenses.getByIdIncludingDeleted(expenseId)
        assertTrue(tombstone?.isDeleted == true)
        assertEquals(500L, tombstone?.updatedAt)
        assertEquals(1, expenses.getAllIncludingDeleted().size)
        assertEquals(0L, expenses.confirmedTotal(cycleId, envelopeId))
    }

    @Test
    fun allocationIsUniquePerCycleAndEnvelope() = runBlocking {
        val envelopeId = "env-savings"
        envelopes.insert(
            EnvelopeEntity(
                id = envelopeId,
                name = "Savings",
                icon = "savings",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 2,
            )
        )
        val cycleId = "cycle-3"
        cycles.insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2027-02",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        allocations.insertAll(
            listOf(
                EnvelopeAllocationEntity(
                    id = "alloc-1",
                    monthCycleId = cycleId,
                    envelopeId = envelopeId,
                    allocatedAmount = 20_000,
                )
            )
        )

        val updated = allocations.updateAmount(cycleId, envelopeId, 25_000, 300L)
        assertEquals(1, updated)
        assertEquals(25_000L, allocations.getForCycle(cycleId).single().allocatedAmount)
        assertEquals(300L, allocations.getForCycle(cycleId).single().updatedAt)

        val failed = runCatching {
            allocations.insertAll(
                listOf(
                    EnvelopeAllocationEntity(
                        id = "alloc-2",
                        monthCycleId = cycleId,
                        envelopeId = envelopeId,
                        allocatedAmount = 1,
                    )
                )
            )
        }.isFailure
        assertTrue(failed)
    }

    @Test
    fun activeAndArchivedEnvelopesAreSeparated() = runBlocking {
        envelopes.insert(
            EnvelopeEntity(
                id = "env-active",
                name = "Active",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 0,
            )
        )
        envelopes.insert(
            EnvelopeEntity(
                id = "env-old",
                name = "Old",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 1,
                isActive = false,
            )
        )

        val active = envelopes.observeActive().first()
        assertEquals(1, active.size)
        assertEquals("Active", active.single().name)
        assertFalse(envelopes.observeAll().first().single { it.name == "Old" }.isActive)
    }

    @Test
    fun transfersAreScopedToEnvelopeAndCycle() = runBlocking {
        val food = "env-food-t"
        val savings = "env-savings-t"
        envelopes.insertAll(
            listOf(
                EnvelopeEntity(
                    id = food,
                    name = "Food",
                    icon = "category",
                    colorHex = "#0E7C66",
                    monthlyLimit = 0,
                    sortOrder = 0,
                ),
                EnvelopeEntity(
                    id = savings,
                    name = "Savings",
                    icon = "savings",
                    colorHex = "#0E7C66",
                    monthlyLimit = 0,
                    sortOrder = 1,
                ),
            )
        )
        val cycleId = "cycle-4"
        cycles.insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2027-03",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        transfers.insert(
            TransferEntity(
                id = "transfer-1",
                fromEnvelopeId = food,
                toEnvelopeId = savings,
                monthCycleId = cycleId,
                amount = 1_000,
                timestamp = 1_767_225_600_000L,
                note = "Top up savings",
            )
        )

        val cycleTransfers = transfers.getForCycle(cycleId)
        assertEquals(1, cycleTransfers.size)
        assertEquals(1_000L, cycleTransfers.single().amount)
        assertEquals(1, envelopes.transferCount(food))
        assertEquals(0, envelopes.expenseCount(food))

        transfers.softDelete("transfer-1", 900L)
        assertTrue(transfers.getForCycle(cycleId).isEmpty())
        assertEquals(0, envelopes.transferCount(food))
        assertTrue(transfers.getByIdIncludingDeleted("transfer-1")?.isDeleted == true)
    }

    private fun expense(
        envelopeId: String,
        cycleId: String,
        amount: Long,
        status: ExpenseStatus,
    ) = ExpenseEntity(
        id = "expense-$envelopeId-$cycleId-$amount",
        envelopeId = envelopeId,
        monthCycleId = cycleId,
        amount = amount,
        payeeName = "Test payee",
        payeeUpiId = "test@upi",
        note = null,
        timestamp = 1_767_225_600_000L,
        status = status,
        source = ExpenseSource.QR_UPI,
    )
}
