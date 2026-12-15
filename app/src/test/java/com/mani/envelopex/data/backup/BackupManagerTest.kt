package com.mani.envelopex.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.sync.SyncTrigger
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupManagerTest {

    private lateinit var db: EnvelopeXDatabase
    private lateinit var backupManager: BackupManager
    private var syncRequests = 0

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, EnvelopeXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        backupManager = BackupManager(
            context = context,
            db = db,
            syncTrigger = object : SyncTrigger {
                override fun requestSync() {
                    syncRequests++
                }

                override fun requestExpeditedSync() = Unit
            },
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun restoresLegacyVersion2BackupWithNumericIdsIntoUuidTables() = runBlocking {
        val legacy = """
            {
              "format": "envelopex-backup",
              "version": 2,
              "exportedAt": 1767225600000,
              "envelopes": [
                {"id": 1, "name": "Food", "icon": "restaurant", "colorHex": "#0E7C66", "monthlyLimit": 50000, "sortOrder": 0, "isActive": true, "countsTowardDailySpend": true},
                {"id": 2, "name": "Savings", "icon": "savings", "colorHex": "#3F7EA6", "monthlyLimit": 0, "sortOrder": 1, "isActive": true, "countsTowardDailySpend": false}
              ],
              "cycles": [
                {"id": 10, "yearMonth": "2026-12", "salaryAmount": 200000, "creditDate": 1, "startedAt": 1767225600000}
              ],
              "allocations": [
                {"id": 100, "monthCycleId": 10, "envelopeId": 1, "allocatedAmount": 50000},
                {"id": 101, "monthCycleId": 10, "envelopeId": 2, "allocatedAmount": 20000}
              ],
              "expenses": [
                {"id": 1000, "envelopeId": 1, "monthCycleId": 10, "amount": 4000, "payeeName": "Chai shop", "payeeUpiId": "chai@upi", "note": "Tea", "timestamp": 1767225600000, "status": "PENDING", "source": "QR_UPI", "upiTxnId": null, "responseCode": null, "createdAt": 1767225600000}
              ],
              "transfers": [
                {"id": 5000, "fromEnvelopeId": 1, "toEnvelopeId": 2, "monthCycleId": 10, "amount": 3000, "timestamp": 1767225600000, "note": "Save"}
              ]
            }
        """.trimIndent()

        val stats = backupManager.restoreJson(legacy)

        assertEquals(2, stats.envelopes)
        assertEquals(1, stats.expenses)
        assertEquals(1, stats.cycles)

        val envelopes = db.envelopeDao().getAll()
        val food = envelopes.single { it.name == "Food" }
        val savings = envelopes.single { it.name == "Savings" }
        assertEquals(food.id, UUID.fromString(food.id).toString())
        assertTrue(food.countsTowardDailySpend)
        assertEquals(false, savings.countsTowardDailySpend)
        assertNotEquals(food.id, savings.id)

        val cycle = db.monthCycleDao().getLatest()!!
        assertEquals("2026-12", cycle.yearMonth)
        val allocation = db.allocationDao().getForCycle(cycle.id).single { it.envelopeId == food.id }
        assertEquals(50_000L, allocation.allocatedAmount)

        val expense = db.expenseDao().getAll().single()
        assertEquals(ExpenseStatus.PENDING, expense.status)
        assertEquals(food.id, expense.envelopeId)
        assertEquals(cycle.id, expense.monthCycleId)
        assertTrue(expense.updatedAt > 0L)
        assertEquals(false, expense.isDeleted)

        val transfer = db.transferDao().getForCycle(cycle.id).single()
        assertEquals(food.id, transfer.fromEnvelopeId)
        assertEquals(savings.id, transfer.toEnvelopeId)
        assertEquals(cycle.id, transfer.monthCycleId)
        assertEquals(1, syncRequests)
    }

    @Test
    fun version1BackupAppliesDailySpendDefaultsDuringConversion() = runBlocking {
        val legacy = """
            {
              "format": "envelopex-backup",
              "version": 1,
              "exportedAt": 1767225600000,
              "envelopes": [
                {"id": 1, "name": "Food", "icon": "restaurant", "colorHex": "#0E7C66", "monthlyLimit": 50000, "sortOrder": 0, "isActive": true},
                {"id": 2, "name": "Savings", "icon": "savings", "colorHex": "#3F7EA6", "monthlyLimit": 0, "sortOrder": 1, "isActive": true},
                {"id": 3, "name": "Rent/Bills", "icon": "home", "colorHex": "#3F7EA6", "monthlyLimit": 0, "sortOrder": 2, "isActive": true}
              ],
              "cycles": [],
              "allocations": [],
              "expenses": [],
              "transfers": []
            }
        """.trimIndent()

        backupManager.restoreJson(legacy)

        val byName = db.envelopeDao().getAll().associateBy { it.name }
        assertTrue(byName.getValue("Food").countsTowardDailySpend)
        assertEquals(false, byName.getValue("Savings").countsTowardDailySpend)
        assertEquals(false, byName.getValue("Rent/Bills").countsTowardDailySpend)
    }

    @Test
    fun version3ExportRoundTripsUuidEntitiesAndTombstones() = runBlocking {
        backupManager.restoreJson(LEGACY_V2)
        val expense = db.expenseDao().getAll().single()
        db.expenseDao().softDelete(expense.id, updatedAt = 123_456L)

        val exported = backupManager.exportToJsonString()
        assertTrue(exported.contains("\"version\": 3"))
        assertTrue(exported.contains("\"isDeleted\": true"))

        // Wipe local storage and restore the new backup.
        db.expenseDao().clear()
        db.transferDao().clear()
        db.allocationDao().clear()
        db.monthCycleDao().clear()
        db.envelopeDao().clear()

        val stats = backupManager.restoreJson(exported)

        assertEquals(2, stats.envelopes)
        assertEquals(1, stats.expenses)
        val restored = db.expenseDao().getByIdIncludingDeleted(expense.id)!!
        assertEquals(123_456L, restored.updatedAt)
        assertTrue(restored.isDeleted)
        assertTrue(db.expenseDao().getAll().isEmpty())
    }

    @Test
    fun invalidBackupsAreRejectedBeforeClearingExistingData() = runBlocking {
        backupManager.restoreJson(LEGACY_V2)
        val before = db.envelopeDao().getAll().size

        val brokenReference = LEGACY_V2.replace(
            "\"envelopeId\": 1, \"monthCycleId\": 10, \"amount\": 4000",
            "\"envelopeId\": 99, \"monthCycleId\": 10, \"amount\": 4000",
        )
        val result = runCatching { backupManager.restoreJson(brokenReference) }
        assertTrue(result.isFailure)
        assertEquals(before, db.envelopeDao().getAll().size)
        assertEquals(1, db.expenseDao().getAll().size)

        val notBackup = runCatching { backupManager.restoreJson("{\"format\":\"other\",\"version\":3}") }
        assertTrue(notBackup.isFailure)
        assertEquals(before, db.envelopeDao().getAll().size)
    }

    private companion object {
        val LEGACY_V2 = """
            {
              "format": "envelopex-backup",
              "version": 2,
              "exportedAt": 1767225600000,
              "envelopes": [
                {"id": 1, "name": "Food", "icon": "restaurant", "colorHex": "#0E7C66", "monthlyLimit": 50000, "sortOrder": 0, "isActive": true, "countsTowardDailySpend": true},
                {"id": 2, "name": "Savings", "icon": "savings", "colorHex": "#3F7EA6", "monthlyLimit": 0, "sortOrder": 1, "isActive": true, "countsTowardDailySpend": false}
              ],
              "cycles": [
                {"id": 10, "yearMonth": "2026-12", "salaryAmount": 200000, "creditDate": 1, "startedAt": 1767225600000}
              ],
              "allocations": [
                {"id": 100, "monthCycleId": 10, "envelopeId": 1, "allocatedAmount": 50000}
              ],
              "expenses": [
                {"id": 1000, "envelopeId": 1, "monthCycleId": 10, "amount": 4000, "payeeName": "Chai shop", "payeeUpiId": "chai@upi", "note": "Tea", "timestamp": 1767225600000, "status": "PENDING", "source": "QR_UPI", "upiTxnId": null, "responseCode": null, "createdAt": 1767225600000}
              ],
              "transfers": [
                {"id": 5000, "fromEnvelopeId": 1, "toEnvelopeId": 2, "monthCycleId": 10, "amount": 3000, "timestamp": 1767225600000, "note": "Save"}
              ]
            }
        """.trimIndent()
    }
}
