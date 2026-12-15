package com.mani.envelopex.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.sync.SyncTrigger
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies the durable sync queue contract of [EnvelopeRepository]: the Room write is
 * already visible when the trigger fires, and payment events request expedited work
 * while ordinary edits request normal work.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncQueueTest {

    private lateinit var db: EnvelopeXDatabase
    private lateinit var trigger: RecordingTrigger
    private lateinit var repository: EnvelopeRepository
    private var now = 10_000L

    private val envelopeId = "env-1"
    private val cycleId = "cycle-1"

    private class RecordingTrigger(
        private val onTrigger: (String) -> Unit = {},
    ) : SyncTrigger {
        val events = mutableListOf<String>()

        override fun requestSync() {
            events += "normal"
            onTrigger("normal")
        }

        override fun requestExpeditedSync() {
            events += "expedited"
            onTrigger("expedited")
        }
    }

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, EnvelopeXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.envelopeDao().insert(
            EnvelopeEntity(
                id = envelopeId,
                name = "Food",
                icon = "restaurant",
                colorHex = "#0E7C66",
                monthlyLimit = 50_000,
                sortOrder = 0,
                updatedAt = now,
            )
        )
        db.monthCycleDao().insert(
            MonthCycleEntity(
                id = cycleId,
                yearMonth = "2026-12",
                salaryAmount = 100_000,
                creditDate = 1,
                startedAt = now,
                updatedAt = now,
            )
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun newRepository(trigger: SyncTrigger): EnvelopeRepository =
        EnvelopeRepository(db, trigger, clock = { now })

    @Test
    fun pendingPaymentIsInRoomBeforeExpeditedSyncIsEnqueued() = runBlocking {
        var pendingVisibleAtTrigger = -1
        var storedAtTrigger: String? = null
        val recording = RecordingTrigger { event ->
            if (event == "expedited") {
                pendingVisibleAtTrigger = runBlocking { db.expenseDao().observePending().first().size }
                storedAtTrigger = runBlocking {
                    db.expenseDao().observePending().first().firstOrNull()?.status?.name
                }
            }
        }
        repository = newRepository(recording)

        val expenseId = repository.createPendingPayment(
            envelopeId = envelopeId,
            monthCycleId = cycleId,
            amountPaise = 1_500L,
            payeeName = "Chai shop",
            payeeUpiId = "chai@upi",
            note = "Tea",
        )

        // The row was already committed when the expedited trigger ran.
        assertEquals(1, pendingVisibleAtTrigger)
        assertEquals("PENDING", storedAtTrigger)
        assertEquals(listOf("expedited"), recording.events)
        assertNotNull(db.expenseDao().getById(expenseId))
    }

    @Test
    fun confirmCancelEditAndDeleteAllRequestExpeditedSync() = runBlocking {
        trigger = RecordingTrigger()
        repository = newRepository(trigger)
        val pendingId = repository.createPendingPayment(
            envelopeId = envelopeId,
            monthCycleId = cycleId,
            amountPaise = 1_500L,
            payeeName = "Chai shop",
            payeeUpiId = "chai@upi",
            note = null,
        )
        trigger.events.clear()

        now += 1000
        repository.updateExpenseStatus(pendingId, ExpenseStatus.CONFIRMED, "txn-1", "SUCCESS")
        val confirmed = db.expenseDao().getById(pendingId)!!
        assertEquals(ExpenseStatus.CONFIRMED, confirmed.status)
        assertEquals(now, confirmed.updatedAt)

        now += 1000
        repository.updateExpense(confirmed.toDomainForTest(amountPaise = 2_000L, payeeName = "Chai shop updated"))

        now += 1000
        repository.deleteExpense(pendingId)
        assertTrue(db.expenseDao().getByIdIncludingDeleted(pendingId)!!.isDeleted)

        assertEquals(listOf("expedited", "expedited", "expedited"), trigger.events)
    }

    @Test
    fun markPendingAsManuallyPaidAlsoUsesExpeditedSync() = runBlocking {
        trigger = RecordingTrigger()
        repository = newRepository(trigger)
        val pendingId = repository.createPendingPayment(
            envelopeId = envelopeId,
            monthCycleId = cycleId,
            amountPaise = 2_000L,
            payeeName = "Shop",
            payeeUpiId = null,
            note = null,
        )
        trigger.events.clear()

        now += 500
        repository.markPendingAsManuallyPaid(pendingId)

        assertEquals(listOf("expedited"), trigger.events)
        val stored = db.expenseDao().getById(pendingId)!!
        assertEquals(ExpenseStatus.CONFIRMED, stored.status)
        assertEquals(now, stored.updatedAt)
    }

    @Test
    fun ordinaryLedgerEditsRequestNormalSyncAndOtherPaymentStatusesAlsoExpedite() = runBlocking {
        trigger = RecordingTrigger()
        repository = newRepository(trigger)

        now += 100
        val confirmedExpenseId = repository.addExpense(
            envelopeId = envelopeId,
            monthCycleId = cycleId,
            amountPaise = 3_000L,
            payeeName = "Lunch",
            payeeUpiId = null,
            note = null,
            timestamp = now,
            status = ExpenseStatus.CONFIRMED,
            source = com.mani.envelopex.domain.model.ExpenseSource.MANUAL,
        )
        assertEquals(listOf("normal"), trigger.events)

        now += 100
        val envelopeId2 = repository.addEnvelope(
            name = "Travel",
            icon = "commute",
            colorHex = "#3F7EA6",
            monthlyLimitPaise = 10_000L,
            initialAllocationPaise = 10_000L,
        )
        val transferId = repository.moveMoney(
            fromEnvelopeId = envelopeId,
            toEnvelopeId = envelopeId2,
            monthCycleId = cycleId,
            amountPaise = 5_000L,
        )
        repository.deleteTransfer(transferId)
        repository.updateEnvelope(
            envelopeId = envelopeId2,
            name = "Travel",
            icon = "commute",
            colorHex = "#3F7EA6",
            monthlyLimitPaise = 12_000L,
            updateCurrentAllocation = true,
            countsTowardDailySpend = true,
        )
        repository.deleteAllData()

        // addExpense, addEnvelope, moveMoney, deleteTransfer, updateEnvelope, deleteAllData
        assertEquals(listOf("normal", "normal", "normal", "normal", "normal", "normal"), trigger.events)

        // AllAddExpense(PENDING) on the freshly wiped data is impossible; use a fresh
        // repository-free insert path via createInitialMonth to verify PENDING again.
        trigger.events.clear()
        val newCycleId = repository.createInitialMonth(
            salaryPaise = 50_000L,
            creditDay = 1,
            yearMonth = "2027-01",
            drafts = listOf(
                com.mani.envelopex.domain.model.EnvelopeDraft(
                    name = "Food",
                    icon = "restaurant",
                    colorHex = "#0E7C66",
                    allocationPaise = 50_000L,
                    countsTowardDailySpend = true,
                )
            ),
            rolloverRule = com.mani.envelopex.domain.model.RolloverRule.CARRY,
        )
        assertEquals(listOf("normal"), trigger.events)
        val newEnvelopeId = db.envelopeDao().getAll().single().id
        trigger.events.clear()
        now += 100

        val cancelledPendingId = repository.addExpense(
            envelopeId = newEnvelopeId,
            monthCycleId = newCycleId,
            amountPaise = 1_000L,
            payeeName = "Auto",
            payeeUpiId = null,
            note = null,
            timestamp = now,
            status = ExpenseStatus.PENDING,
            source = com.mani.envelopex.domain.model.ExpenseSource.MANUAL,
        )
        assertEquals(listOf("expedited"), trigger.events)
        now += 100
        repository.updateExpenseStatus(cancelledPendingId, ExpenseStatus.CANCELLED)
        assertEquals(listOf("expedited", "expedited"), trigger.events)

        // `confirmedExpenseId` was part of the pre-wipe ledger; the wipe tombstones it.
        assertTrue(db.expenseDao().getByIdIncludingDeleted(confirmedExpenseId)!!.isDeleted)
    }

    private fun com.mani.envelopex.data.db.ExpenseEntity.toDomainForTest(
        amountPaise: Long,
        payeeName: String,
    ) = com.mani.envelopex.domain.model.Expense(
        id = id,
        envelopeId = envelopeId,
        monthCycleId = monthCycleId,
        amountPaise = amountPaise,
        payeeName = payeeName,
        payeeUpiId = payeeUpiId,
        note = note,
        timestamp = timestamp,
        status = status,
        source = source,
        upiTxnId = upiTxnId,
        responseCode = responseCode,
    )
}
