package com.mani.envelopex.data.sync

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.preferences.PreferencesRepository
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

/**
 * Applies a merged payload to a real (in-memory) Room database through
 * [RoomSyncLocalStore], covering natural-key reconciliation that pure merger tests
 * cannot exercise.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomSyncLocalStoreTest {

    private lateinit var db: EnvelopeXDatabase
    private lateinit var tempDir: File
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, EnvelopeXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = Files.createTempDirectory("envelopex-prefs").toFile()
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        tempDir.deleteRecursively()
    }

    private fun localStore(): RoomSyncLocalStore {
        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { File(tempDir, "prefs.preferences_pb") },
        )
        return RoomSyncLocalStore(db, PreferencesRepository(dataStore))
    }

    @Test
    fun applyingMergedPayloadReconcilesCyclesWithTheSameYearMonth() = runBlocking {
        val envelope = EnvelopeEntity(
            id = "env-1",
            name = "Food",
            icon = "restaurant",
            colorHex = "#0E7C66",
            monthlyLimit = 10_000,
            sortOrder = 0,
            updatedAt = 100,
        )
        val localCycle = MonthCycleEntity(
            id = "cycle-local",
            yearMonth = "2026-12",
            salaryAmount = 100_000,
            creditDate = 1,
            startedAt = 100,
            updatedAt = 100,
        )
        val localAllocation = EnvelopeAllocationEntity(
            id = "alloc-local",
            monthCycleId = "cycle-local",
            envelopeId = "env-1",
            allocatedAmount = 10_000,
            updatedAt = 100,
        )
        val localExpense = ExpenseEntity(
            id = "exp-local",
            envelopeId = "env-1",
            monthCycleId = "cycle-local",
            amount = 1_200,
            payeeName = "Chai",
            payeeUpiId = "chai@upi",
            note = null,
            timestamp = 100,
            status = ExpenseStatus.PENDING,
            source = ExpenseSource.QR_UPI,
            createdAt = 100,
            updatedAt = 100,
        )
        db.envelopeDao().insert(envelope)
        db.monthCycleDao().insert(localCycle)
        db.allocationDao().insertAll(listOf(localAllocation))
        db.expenseDao().insert(localExpense)

        // Another device created the same month with a different UUID and a newer write.
        val remoteCycle = localCycle.copy(id = "cycle-remote", updatedAt = 200)
        val remoteAllocation = localAllocation.copy(id = "alloc-remote", monthCycleId = "cycle-remote", updatedAt = 200)
        val remoteExpense = localExpense.copy(id = "exp-remote", monthCycleId = "cycle-remote", updatedAt = 200)
        val localPayload = SyncPayload(
            envelopes = listOf(envelope),
            cycles = listOf(localCycle),
            allocations = listOf(localAllocation),
            expenses = listOf(localExpense),
        )
        val remotePayload = SyncPayload(
            envelopes = listOf(envelope),
            cycles = listOf(remoteCycle),
            allocations = listOf(remoteAllocation),
            expenses = listOf(remoteExpense),
        )
        val merged = SyncMerger.merge(localPayload, remotePayload)
        assertEquals(listOf("cycle-remote"), merged.cycles.map { it.id })

        localStore().applyPayload(merged)

        // Unique yearMonth index is satisfied and no duplicate cycle remains.
        val cycles = db.monthCycleDao().getAllIncludingDeleted()
        assertEquals(listOf("cycle-remote"), cycles.map { it.id })
        assertEquals("2026-12", cycles.single().yearMonth)
        // Both devices' pending expenses survive, re-parented to the winning cycle.
        val expenses = db.expenseDao().getAllIncludingDeleted()
        assertEquals(setOf("exp-local", "exp-remote"), expenses.map { it.id }.toSet())
        assertTrue(expenses.all { it.monthCycleId == "cycle-remote" })
        assertTrue(expenses.all { it.status == ExpenseStatus.PENDING })
        // The allocation for the same (cycle, envelope) collapsed to the newer one.
        val allocations = db.allocationDao().getForCycle("cycle-remote")
        assertEquals(1, allocations.size)
        assertEquals("alloc-remote", allocations.single().id)
        assertEquals(10_000L, allocations.single().allocatedAmount)
    }

    @Test
    fun applyingPayloadSoftDeletesPropagateAsHiddenLocalRows() = runBlocking {
        val envelope = EnvelopeEntity(
            id = "env-1",
            name = "Food",
            icon = "restaurant",
            colorHex = "#0E7C66",
            monthlyLimit = 10_000,
            sortOrder = 0,
            updatedAt = 100,
        )
        val cycle = MonthCycleEntity(
            id = "cycle-1",
            yearMonth = "2026-12",
            salaryAmount = 100_000,
            creditDate = 1,
            startedAt = 100,
            updatedAt = 100,
        )
        val expense = ExpenseEntity(
            id = "exp-1",
            envelopeId = "env-1",
            monthCycleId = "cycle-1",
            amount = 1_200,
            payeeName = "Chai",
            payeeUpiId = "chai@upi",
            note = null,
            timestamp = 100,
            status = ExpenseStatus.PENDING,
            source = ExpenseSource.QR_UPI,
            createdAt = 100,
            updatedAt = 100,
        )
        val localPayload = SyncPayload(
            envelopes = listOf(envelope),
            cycles = listOf(cycle),
            expenses = listOf(expense),
        )
        db.envelopeDao().insert(envelope)
        db.monthCycleDao().insert(cycle)
        db.expenseDao().insert(expense)

        // Remote deleted the pending expense and confirmed it on another? No: delete wins
        // at the same timestamp and the tombstone is applied locally.
        val remotePayload = SyncPayload(
            envelopes = listOf(envelope),
            cycles = listOf(cycle),
            expenses = listOf(expense.copy(isDeleted = true, updatedAt = 200)),
        )
        val merged = SyncMerger.merge(localPayload, remotePayload)
        localStore().applyPayload(merged)

        assertTrue(db.expenseDao().observePending().first().isEmpty())
        assertTrue(db.expenseDao().observeAll().first().isEmpty())
        val tombstone = db.expenseDao().getByIdIncludingDeleted("exp-1")!!
        assertTrue(tombstone.isDeleted)
        assertEquals(200L, tombstone.updatedAt)
    }
}
