package com.mani.envelopex.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/**
 * Runs the real Room migrations against a SQLite database populated with legacy numeric
 * ids. Verifies both schema validation and data preservation (primary/foreign keys,
 * kinds, flags, and the synthetic updatedAt/isDeleted columns).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseMigrationTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun legacyDb(name: String, version: Int, seed: (SupportSQLiteDatabase) -> Unit) {
        context.deleteDatabase(name)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(version) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createLegacySchema(db, version)
                        seed(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()
    }

    private fun createLegacySchema(db: SupportSQLiteDatabase, version: Int) {
        val spendColumn = if (version >= 2) {
            ", `countsTowardDailySpend` INTEGER NOT NULL DEFAULT 1"
        } else {
            ""
        }
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `envelopes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `icon` TEXT NOT NULL, `colorHex` TEXT NOT NULL, " +
                "`monthlyLimit` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                "`isActive` INTEGER NOT NULL$spendColumn)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `month_cycles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`yearMonth` TEXT NOT NULL, `salaryAmount` INTEGER NOT NULL, " +
                "`creditDate` INTEGER NOT NULL, `startedAt` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `envelope_allocations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`monthCycleId` INTEGER NOT NULL, `envelopeId` INTEGER NOT NULL, `allocatedAmount` INTEGER NOT NULL, " +
                "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`envelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `expenses` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`envelopeId` INTEGER NOT NULL, `monthCycleId` INTEGER NOT NULL, `amount` INTEGER NOT NULL, " +
                "`payeeName` TEXT NOT NULL, `payeeUpiId` TEXT, `note` TEXT, `timestamp` INTEGER NOT NULL, " +
                "`status` TEXT NOT NULL, `source` TEXT NOT NULL, `upiTxnId` TEXT, `responseCode` TEXT, " +
                "`createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`envelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `transfers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`fromEnvelopeId` INTEGER NOT NULL, `toEnvelopeId` INTEGER NOT NULL, `monthCycleId` INTEGER NOT NULL, " +
                "`amount` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `note` TEXT, " +
                "FOREIGN KEY(`fromEnvelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`toEnvelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_month_cycles_yearMonth` ON `month_cycles` (`yearMonth`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelopes_isActive` ON `envelopes` (`isActive`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelopes_sortOrder` ON `envelopes` (`sortOrder`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_monthCycleId` ON `envelope_allocations` (`monthCycleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_envelopeId` ON `envelope_allocations` (`envelopeId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_envelope_allocations_monthCycleId_envelopeId` ON `envelope_allocations` (`monthCycleId`, `envelopeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_envelopeId` ON `expenses` (`envelopeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_monthCycleId` ON `expenses` (`monthCycleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_status` ON `expenses` (`status`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_timestamp` ON `expenses` (`timestamp`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_fromEnvelopeId` ON `transfers` (`fromEnvelopeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_toEnvelopeId` ON `transfers` (`toEnvelopeId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_monthCycleId` ON `transfers` (`monthCycleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_timestamp` ON `transfers` (`timestamp`)")
    }

    private fun seedCommon(db: SupportSQLiteDatabase, version: Int) {
        if (version >= 2) {
            db.execSQL(
                "INSERT INTO envelopes (id, name, icon, colorHex, monthlyLimit, sortOrder, isActive, countsTowardDailySpend) " +
                    "VALUES (1, 'Food', 'restaurant', '#0E7C66', 50000, 0, 1, 1)"
            )
            db.execSQL(
                "INSERT INTO envelopes (id, name, icon, colorHex, monthlyLimit, sortOrder, isActive, countsTowardDailySpend) " +
                    "VALUES (2, 'Savings', 'savings', '#3F7EA6', 0, 1, 1, 0)"
            )
        } else {
            db.execSQL(
                "INSERT INTO envelopes (id, name, icon, colorHex, monthlyLimit, sortOrder, isActive) " +
                    "VALUES (1, 'Food', 'restaurant', '#0E7C66', 50000, 0, 1)"
            )
            db.execSQL(
                "INSERT INTO envelopes (id, name, icon, colorHex, monthlyLimit, sortOrder, isActive) " +
                    "VALUES (2, 'Savings', 'savings', '#3F7EA6', 0, 1, 1)"
            )
        }
        db.execSQL(
            "INSERT INTO month_cycles (id, yearMonth, salaryAmount, creditDate, startedAt) " +
                "VALUES (10, '2026-12', 200000, 1, 1767225600000)"
        )
        db.execSQL(
            "INSERT INTO envelope_allocations (id, monthCycleId, envelopeId, allocatedAmount) " +
                "VALUES (100, 10, 1, 50000)"
        )
        db.execSQL(
            "INSERT INTO envelope_allocations (id, monthCycleId, envelopeId, allocatedAmount) " +
                "VALUES (101, 10,2, 20000)"
        )
        db.execSQL(
            "INSERT INTO expenses (id, envelopeId, monthCycleId, amount, payeeName, payeeUpiId, note, " +
                "timestamp, status, source, upiTxnId, responseCode, createdAt) " +
                "VALUES (1000, 1, 10, 4000, 'Chai shop', 'chai@upi', 'Tea', 1767225600000, " +
                "'CONFIRMED', 'QR_UPI', 'txn-1', 'SUCCESS', 1767225600000)"
        )
        db.execSQL(
            "INSERT INTO transfers (id, fromEnvelopeId, toEnvelopeId, monthCycleId, amount, timestamp, note) " +
                "VALUES (5000, 1, 2, 10, 3000, 1767225600000, 'Save a little')"
        )
    }

    private fun openRoom(name: String): EnvelopeXDatabase = Room.databaseBuilder(
        context,
        EnvelopeXDatabase::class.java,
        name,
    )
        .addMigrations(*DatabaseMigrations.ALL)
        .allowMainThreadQueries()
        .build()

    @Test
    fun migration2To3PreservesEveryRecordAndRelationshipWithUuidKeys() = runBlocking {
        val name = "migration-2-3.db"
        legacyDb(name, 2) { seedCommon(it, 2) }
        val db = openRoom(name)
        try {
            val envelopes = db.envelopeDao().getAll()
            assertEquals(setOf("Food", "Savings"), envelopes.map { it.name }.toSet())
            val food = envelopes.single { it.name == "Food" }
            val savings = envelopes.single { it.name == "Savings" }
            assertTrue(food.countsTowardDailySpend)
            assertFalse(savings.countsTowardDailySpend)
            envelopes.forEach { entity ->
                assertEquals(entity.id, UUID.fromString(entity.id).toString())
                assertFalse(entity.isDeleted)
                assertTrue(entity.updatedAt > 0L)
            }
            assertNotEquals(food.id, savings.id)

            val cycle = db.monthCycleDao().getLatest()
            assertNotNull(cycle)
            cycle!!
            assertEquals("2026-12", cycle.yearMonth)
            assertEquals(200_000L, cycle.salaryAmount)
            assertEquals(cycle.id, UUID.fromString(cycle.id).toString())
            assertFalse(cycle.isDeleted)

            val allocations = db.allocationDao().getForCycle(cycle.id)
            assertEquals(2, allocations.size)
            val foodAlloc = allocations.single { it.envelopeId == food.id }
            val savingsAlloc = allocations.single { it.envelopeId == savings.id }
            assertEquals(50_000L, foodAlloc.allocatedAmount)
            assertEquals(20_000L, savingsAlloc.allocatedAmount)
            allocations.forEach {
                assertEquals(it.id, UUID.fromString(it.id).toString())
                assertFalse(it.isDeleted)
                assertTrue(it.updatedAt > 0L)
            }

            val expense = db.expenseDao().getAll().single()
            assertEquals(food.id, expense.envelopeId)
            assertEquals(cycle.id, expense.monthCycleId)
            assertEquals(4_000L, expense.amount)
            assertEquals("Chai shop", expense.payeeName)
            assertEquals(ExpenseStatus.CONFIRMED, expense.status)
            assertEquals("txn-1", expense.upiTxnId)
            assertEquals("Tea", expense.note)
            assertEquals(expense.id, UUID.fromString(expense.id).toString())
            assertEquals(4_000L, db.expenseDao().confirmedTotal(cycle.id, food.id))

            val transfer = db.transferDao().getForCycle(cycle.id).single()
            assertEquals(food.id, transfer.fromEnvelopeId)
            assertEquals(savings.id, transfer.toEnvelopeId)
            assertEquals(cycle.id, transfer.monthCycleId)
            assertEquals(3_000L, transfer.amount)
            assertEquals("Save a little", transfer.note)
            assertEquals(transfer.id, UUID.fromString(transfer.id).toString())

            // Fresh all-including-deleted reads used by the sync engine still see the rows.
            assertEquals(2, db.envelopeDao().getAllIncludingDeleted().size)
            assertEquals(1, db.expenseDao().getAllIncludingDeleted().size)
            assertEquals(1, db.transferDao().getAllIncludingDeleted().size)
            assertTrue(db.envelopeDao().observeActive().first().isNotEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun migration1To3AppliesDailySpendDefaultsBeforeUuidConversion() = runBlocking {
        val name = "migration-1-3.db"
        legacyDb(name, 1) { seedCommon(it, 1) }
        val db = openRoom(name)
        try {
            val envelopes = db.envelopeDao().getAll()
            val food = envelopes.single { it.name == "Food" }
            val savings = envelopes.single { it.name == "Savings" }
            assertTrue(food.countsTowardDailySpend)
            // MIGRATION_1_2 marks Savings as non-spendable; the flag must survive 2 -> 3.
            assertFalse(savings.countsTowardDailySpend)
            assertEquals(savings.id, db.allocationDao().getForCycle(db.monthCycleDao().getLatest()!!.id)
                .single { it.allocatedAmount == 20_000L }.envelopeId)
            assertEquals(food.id, db.expenseDao().getAll().single().envelopeId)
        } finally {
            db.close()
        }
    }

    @Test
    fun softDeletedRecordsAreHiddenFromNormalReadsButKeptForSync() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, EnvelopeXDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val envelope = EnvelopeEntity(name = "Food", icon = "restaurant", colorHex = "#0E7C66", monthlyLimit = 10_000, sortOrder = 0, updatedAt = 10)
            val cycle = MonthCycleEntity(yearMonth = "2026-12", salaryAmount = 100_000, creditDate = 1, startedAt = 1, updatedAt = 10)
            val expense = ExpenseEntity(
                envelopeId = envelope.id,
                monthCycleId = cycle.id,
                amount = 2_500,
                payeeName = "Shop",
                payeeUpiId = null,
                note = null,
                timestamp = 1,
                status = ExpenseStatus.PENDING,
                source = com.mani.envelopex.domain.model.ExpenseSource.QR_UPI,
                createdAt = 1,
                updatedAt = 10,
            )
            db.envelopeDao().insert(envelope)
            db.monthCycleDao().insert(cycle)
            db.expenseDao().insert(expense)
            assertFalse(expense.isDeleted)
            assertEquals(1, db.expenseDao().observePending().first().size)

            db.expenseDao().softDelete(expense.id, updatedAt = 999)

            assertEquals(null, db.expenseDao().getById(expense.id))
            assertTrue(db.expenseDao().observeAll().first().isEmpty())
            assertTrue(db.expenseDao().observePending().first().isEmpty())
            val tombstone = db.expenseDao().getByIdIncludingDeleted(expense.id)!!
            assertTrue(tombstone.isDeleted)
            assertEquals(999L, tombstone.updatedAt)
        } finally {
            db.close()
        }
    }
}
