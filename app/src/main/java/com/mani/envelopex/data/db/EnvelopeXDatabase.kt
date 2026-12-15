package com.mani.envelopex.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.Callback
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus

@Database(
    entities = [
        EnvelopeEntity::class,
        MonthCycleEntity::class,
        EnvelopeAllocationEntity::class,
        ExpenseEntity::class,
        TransferEntity::class,
    ],
    version = EnvelopeXDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class EnvelopeXDatabase : RoomDatabase() {

    abstract fun envelopeDao(): EnvelopeDao
    abstract fun monthCycleDao(): MonthCycleDao
    abstract fun allocationDao(): AllocationDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun transferDao(): TransferDao

    companion object {
        const val VERSION = 3
        const val NAME = "envelopex.db"

        fun build(context: Context): EnvelopeXDatabase =
            Room.databaseBuilder(context, EnvelopeXDatabase::class.java, NAME)
                .addMigrations(*DatabaseMigrations.ALL)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        super.onOpen(db)
                        db.execSQL("PRAGMA foreign_keys = ON")
                    }
                })
                .build()
    }
}

/**
 * Register every schema migration here:
 *  - 1 -> 2 adds the per-envelope daily-spend flag.
 *  - 2 -> 3 converts every primary/foreign key to UUID strings and adds
 *    updatedAt + isDeleted (soft delete) to every synced table.
 */
object DatabaseMigrations {

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `envelopes` ADD COLUMN `countsTowardDailySpend` INTEGER NOT NULL DEFAULT 1"
            )
            db.execSQL(
                "UPDATE `envelopes` SET `countsTowardDailySpend` = 0 " +
                    "WHERE `icon` = 'savings' OR LOWER(`name`) = 'savings' " +
                    "OR LOWER(`name`) = 'rent/bills'"
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {

            data class OldEnvelope(
                val id: Long,
                val name: String,
                val icon: String,
                val colorHex: String,
                val monthlyLimit: Long,
                val sortOrder: Int,
                val isActive: Boolean,
                val countsTowardDailySpend: Boolean,
            )

            data class OldCycle(
                val id: Long,
                val yearMonth: String,
                val salaryAmount: Long,
                val creditDate: Int,
                val startedAt: Long,
            )

            data class OldAllocation(
                val id: Long,
                val monthCycleId: Long,
                val envelopeId: Long,
                val allocatedAmount: Long,
            )

            data class OldExpense(
                val id: Long,
                val envelopeId: Long,
                val monthCycleId: Long,
                val amount: Long,
                val payeeName: String,
                val payeeUpiId: String?,
                val note: String?,
                val timestamp: Long,
                val status: String,
                val source: String,
                val upiTxnId: String?,
                val responseCode: String?,
                val createdAt: Long,
            )

            data class OldTransfer(
                val id: Long,
                val fromEnvelopeId: Long,
                val toEnvelopeId: Long,
                val monthCycleId: Long,
                val amount: Long,
                val timestamp: Long,
                val note: String?,
            )

            fun readEnvelopes(): List<OldEnvelope> {
                val rows = mutableListOf<OldEnvelope>()
                db.query(
                    "SELECT id, name, icon, colorHex, monthlyLimit, sortOrder, isActive, countsTowardDailySpend FROM envelopes"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += OldEnvelope(
                            id = cursor.getLong(0),
                            name = cursor.getString(1),
                            icon = cursor.getString(2),
                            colorHex = cursor.getString(3),
                            monthlyLimit = cursor.getLong(4),
                            sortOrder = cursor.getInt(5),
                            isActive = cursor.getInt(6) != 0,
                            countsTowardDailySpend = cursor.getInt(7) != 0,
                        )
                    }
                }
                return rows
            }

            fun readCycles(): List<OldCycle> {
                val rows = mutableListOf<OldCycle>()
                db.query(
                    "SELECT id, yearMonth, salaryAmount, creditDate, startedAt FROM month_cycles"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += OldCycle(
                            id = cursor.getLong(0),
                            yearMonth = cursor.getString(1),
                            salaryAmount = cursor.getLong(2),
                            creditDate = cursor.getInt(3),
                            startedAt = cursor.getLong(4),
                        )
                    }
                }
                return rows
            }

            fun readAllocations(): List<OldAllocation> {
                val rows = mutableListOf<OldAllocation>()
                db.query(
                    "SELECT id, monthCycleId, envelopeId, allocatedAmount FROM envelope_allocations"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += OldAllocation(
                            id = cursor.getLong(0),
                            monthCycleId = cursor.getLong(1),
                            envelopeId = cursor.getLong(2),
                            allocatedAmount = cursor.getLong(3),
                        )
                    }
                }
                return rows
            }

            fun readExpenses(): List<OldExpense> {
                val rows = mutableListOf<OldExpense>()
                db.query(
                    "SELECT id, envelopeId, monthCycleId, amount, payeeName, payeeUpiId, note, " +
                        "timestamp, status, source, upiTxnId, responseCode, createdAt FROM expenses"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += OldExpense(
                            id = cursor.getLong(0),
                            envelopeId = cursor.getLong(1),
                            monthCycleId = cursor.getLong(2),
                            amount = cursor.getLong(3),
                            payeeName = cursor.getString(4),
                            payeeUpiId = if (cursor.isNull(5)) null else cursor.getString(5),
                            note = if (cursor.isNull(6)) null else cursor.getString(6),
                            timestamp = cursor.getLong(7),
                            status = cursor.getString(8),
                            source = cursor.getString(9),
                            upiTxnId = if (cursor.isNull(10)) null else cursor.getString(10),
                            responseCode = if (cursor.isNull(11)) null else cursor.getString(11),
                            createdAt = cursor.getLong(12),
                        )
                    }
                }
                return rows
            }

            fun readTransfers(): List<OldTransfer> {
                val rows = mutableListOf<OldTransfer>()
                db.query(
                    "SELECT id, fromEnvelopeId, toEnvelopeId, monthCycleId, amount, timestamp, note FROM transfers"
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += OldTransfer(
                            id = cursor.getLong(0),
                            fromEnvelopeId = cursor.getLong(1),
                            toEnvelopeId = cursor.getLong(2),
                            monthCycleId = cursor.getLong(3),
                            amount = cursor.getLong(4),
                            timestamp = cursor.getLong(5),
                            note = if (cursor.isNull(6)) null else cursor.getString(6),
                        )
                    }
                }
                return rows
            }

            val oldEnvelopes = readEnvelopes()
            val oldCycles = readCycles()
            val oldAllocations = readAllocations()
            val oldExpenses = readExpenses()
            val oldTransfers = readTransfers()

            val mapping = UuidMigrationMapper.map(
                LegacyIdSets(
                    envelopes = oldEnvelopes.map { it.id },
                    cycles = oldCycles.map { it.id },
                    allocations = oldAllocations.map { it.id },
                    expenses = oldExpenses.map { it.id },
                    transfers = oldTransfers.map { it.id },
                )
            )
            val now = System.currentTimeMillis()

            // Rename old tables first. SQLite updates foreign-key references inside the
            // other old tables, so the new tables can use the canonical final names.
            db.execSQL("ALTER TABLE `envelopes` RENAME TO `envelopes_old`")
            db.execSQL("ALTER TABLE `month_cycles` RENAME TO `month_cycles_old`")
            db.execSQL("ALTER TABLE `envelope_allocations` RENAME TO `envelope_allocations_old`")
            db.execSQL("ALTER TABLE `expenses` RENAME TO `expenses_old`")
            db.execSQL("ALTER TABLE `transfers` RENAME TO `transfers_old`")

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `envelopes` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `icon` TEXT NOT NULL, " +
                    "`colorHex` TEXT NOT NULL, `monthlyLimit` INTEGER NOT NULL, " +
                    "`sortOrder` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, " +
                    "`countsTowardDailySpend` INTEGER NOT NULL DEFAULT 1, " +
                    "`updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `month_cycles` (" +
                    "`id` TEXT NOT NULL, `yearMonth` TEXT NOT NULL, " +
                    "`salaryAmount` INTEGER NOT NULL, `creditDate` INTEGER NOT NULL, " +
                    "`startedAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "`isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `envelope_allocations` (" +
                    "`id` TEXT NOT NULL, `monthCycleId` TEXT NOT NULL, " +
                    "`envelopeId` TEXT NOT NULL, `allocatedAmount` INTEGER NOT NULL, " +
                    "`updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(`envelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `expenses` (" +
                    "`id` TEXT NOT NULL, `envelopeId` TEXT NOT NULL, " +
                    "`monthCycleId` TEXT NOT NULL, `amount` INTEGER NOT NULL, " +
                    "`payeeName` TEXT NOT NULL, `payeeUpiId` TEXT, `note` TEXT, " +
                    "`timestamp` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, `upiTxnId` TEXT, `responseCode` TEXT, " +
                    "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                    "`isDeleted` INTEGER NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`envelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                    "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `transfers` (" +
                    "`id` TEXT NOT NULL, `fromEnvelopeId` TEXT NOT NULL, " +
                    "`toEnvelopeId` TEXT NOT NULL, `monthCycleId` TEXT NOT NULL, " +
                    "`amount` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `note` TEXT, " +
                    "`updatedAt` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`fromEnvelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                    "FOREIGN KEY(`toEnvelopeId`) REFERENCES `envelopes`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                    "FOREIGN KEY(`monthCycleId`) REFERENCES `month_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )

            oldEnvelopes.forEach { old ->
                db.execSQL(
                    "INSERT INTO `envelopes` (`id`, `name`, `icon`, `colorHex`, `monthlyLimit`, " +
                        "`sortOrder`, `isActive`, `countsTowardDailySpend`, `updatedAt`, `isDeleted`) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        mapping.envelopes.getValue(old.id),
                        old.name,
                        old.icon,
                        old.colorHex,
                        old.monthlyLimit,
                        old.sortOrder,
                        if (old.isActive) 1 else 0,
                        if (old.countsTowardDailySpend) 1 else 0,
                        now,
                        0,
                    ),
                )
            }
            oldCycles.forEach { old ->
                db.execSQL(
                    "INSERT INTO `month_cycles` (`id`, `yearMonth`, `salaryAmount`, `creditDate`, " +
                        "`startedAt`, `updatedAt`, `isDeleted`) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        mapping.cycles.getValue(old.id),
                        old.yearMonth,
                        old.salaryAmount,
                        old.creditDate,
                        old.startedAt,
                        now,
                        0,
                    ),
                )
            }
            oldAllocations.forEach { old ->
                db.execSQL(
                    "INSERT INTO `envelope_allocations` (`id`, `monthCycleId`, `envelopeId`, " +
                        "`allocatedAmount`, `updatedAt`, `isDeleted`) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        mapping.allocations.getValue(old.id),
                        mapping.cycles.getValue(old.monthCycleId),
                        mapping.envelopes.getValue(old.envelopeId),
                        old.allocatedAmount,
                        now,
                        0,
                    ),
                )
            }
            oldExpenses.forEach { old ->
                db.execSQL(
                    "INSERT INTO `expenses` (`id`, `envelopeId`, `monthCycleId`, `amount`, " +
                        "`payeeName`, `payeeUpiId`, `note`, `timestamp`, `status`, `source`, " +
                        "`upiTxnId`, `responseCode`, `createdAt`, `updatedAt`, `isDeleted`) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        mapping.expenses.getValue(old.id),
                        mapping.envelopes.getValue(old.envelopeId),
                        mapping.cycles.getValue(old.monthCycleId),
                        old.amount,
                        old.payeeName,
                        old.payeeUpiId,
                        old.note,
                        old.timestamp,
                        old.status,
                        old.source,
                        old.upiTxnId,
                        old.responseCode,
                        old.createdAt,
                        now,
                        0,
                    ),
                )
            }
            oldTransfers.forEach { old ->
                db.execSQL(
                    "INSERT INTO `transfers` (`id`, `fromEnvelopeId`, `toEnvelopeId`, " +
                        "`monthCycleId`, `amount`, `timestamp`, `note`, `updatedAt`, `isDeleted`) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    arrayOf<Any?>(
                        mapping.transfers.getValue(old.id),
                        mapping.envelopes.getValue(old.fromEnvelopeId),
                        mapping.envelopes.getValue(old.toEnvelopeId),
                        mapping.cycles.getValue(old.monthCycleId),
                        old.amount,
                        old.timestamp,
                        old.note,
                        now,
                        0,
                    ),
                )
            }

            // Child tables first so foreign-key checks never complain while dropping.
            db.execSQL("DROP TABLE `expenses_old`")
            db.execSQL("DROP TABLE `transfers_old`")
            db.execSQL("DROP TABLE `envelope_allocations_old`")
            db.execSQL("DROP TABLE `month_cycles_old`")
            db.execSQL("DROP TABLE `envelopes_old`")

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelopes_isActive` ON `envelopes` (`isActive`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelopes_sortOrder` ON `envelopes` (`sortOrder`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelopes_updatedAt` ON `envelopes` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_month_cycles_yearMonth` ON `month_cycles` (`yearMonth`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_month_cycles_updatedAt` ON `month_cycles` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_monthCycleId` ON `envelope_allocations` (`monthCycleId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_envelopeId` ON `envelope_allocations` (`envelopeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_monthCycleId_envelopeId` ON `envelope_allocations` (`monthCycleId`, `envelopeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_envelope_allocations_updatedAt` ON `envelope_allocations` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_envelopeId` ON `expenses` (`envelopeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_monthCycleId` ON `expenses` (`monthCycleId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_status` ON `expenses` (`status`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_timestamp` ON `expenses` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_updatedAt` ON `expenses` (`updatedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_fromEnvelopeId` ON `transfers` (`fromEnvelopeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_toEnvelopeId` ON `transfers` (`toEnvelopeId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_monthCycleId` ON `transfers` (`monthCycleId`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_timestamp` ON `transfers` (`timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_updatedAt` ON `transfers` (`updatedAt`)")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
