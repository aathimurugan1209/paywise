package com.mani.envelopex.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.Callback
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase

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
        const val VERSION = 1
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
 * Register every future schema migration here. Version 1 is the initial schema.
 *
 * Example for a future version:
 * ```
 * val MIGRATION_1_2 = object : Migration(1, 2) {
 *     override fun migrate(db: SupportSQLiteDatabase) { ... }
 * }
 * val ALL = arrayOf<Migration>(MIGRATION_1_2)
 * ```
 */
object DatabaseMigrations {
    val ALL: Array<androidx.room.migration.Migration> = emptyArray()
}
