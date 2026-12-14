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
        val envelopeId = envelopes.insert(
            EnvelopeEntity(
                name = "Food",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 10_000,
                sortOrder = 0,
            )
        )
        val cycleId = cycles.insert(
            MonthCycleEntity(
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
        val envelopeId = envelopes.insert(
            EnvelopeEntity(
                name = "Travel",
                icon = "commute",
                colorHex = "#3F7EA6",
                monthlyLimit = 5_000,
                sortOrder = 1,
            )
        )
        val cycleId = cycles.insert(
            MonthCycleEntity(
                yearMonth = "2027-01",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        val expenseId = expenses.insert(
            expense(envelopeId, cycleId, 2_500, ExpenseStatus.PENDING)
        )

        expenses.updateStatus(expenseId, ExpenseStatus.CONFIRMED.name, "txn-1", "SUCCESS")

        val stored = expenses.getById(expenseId)
        assertEquals(ExpenseStatus.CONFIRMED, stored?.status)
        assertEquals("txn-1", stored?.upiTxnId)
        assertEquals(2_500L, expenses.confirmedTotal(cycleId, envelopeId))
        assertTrue(expenses.observePending().first().isEmpty())
    }

    @Test
    fun allocationIsUniquePerCycleAndEnvelope() = runBlocking {
        val envelopeId = envelopes.insert(
            EnvelopeEntity(
                name = "Savings",
                icon = "savings",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 2,
            )
        )
        val cycleId = cycles.insert(
            MonthCycleEntity(
                yearMonth = "2027-02",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        allocations.insertAll(
            listOf(
                EnvelopeAllocationEntity(
                    monthCycleId = cycleId,
                    envelopeId = envelopeId,
                    allocatedAmount = 20_000,
                )
            )
        )

        val updated = allocations.updateAmount(cycleId, envelopeId, 25_000)
        assertEquals(1, updated)
        assertEquals(25_000L, allocations.getForCycle(cycleId).single().allocatedAmount)

        val failed = runCatching {
            allocations.insertAll(
                listOf(
                    EnvelopeAllocationEntity(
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
                name = "Active",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 0,
            )
        )
        envelopes.insert(
            EnvelopeEntity(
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
        val food = envelopes.insert(
            EnvelopeEntity(
                name = "Food",
                icon = "category",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 0,
            )
        )
        val savings = envelopes.insert(
            EnvelopeEntity(
                name = "Savings",
                icon = "savings",
                colorHex = "#0E7C66",
                monthlyLimit = 0,
                sortOrder = 1,
            )
        )
        val cycleId = cycles.insert(
            MonthCycleEntity(
                yearMonth = "2027-03",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = 1_767_225_600_000L,
            )
        )
        transfers.insert(
            TransferEntity(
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
    }

    private fun expense(
        envelopeId: Long,
        cycleId: Long,
        amount: Long,
        status: ExpenseStatus,
    ) = ExpenseEntity(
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
