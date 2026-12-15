package com.mani.envelopex.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

@Serializable
data class BackupFile(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val cycles: List<MonthCycleEntity> = emptyList(),
    val allocations: List<EnvelopeAllocationEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val transfers: List<TransferEntity> = emptyList(),
) {
    companion object {
        const val FORMAT = "envelopex-backup"
        const val VERSION = 2
    }
}

data class BackupStats(
    val envelopes: Int,
    val expenses: Int,
    val cycles: Int,
)

/**
 * JSON backup/restore through the Storage Access Framework. A restore validates all
 * references before clearing anything, then replaces every table in one transaction.
 */
class BackupManager(
    private val context: Context,
    private val db: EnvelopeXDatabase,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportTo(uri: Uri): Result<BackupStats> = withContext(Dispatchers.IO) {
        runCatching {
            val backup = readAll()
            val payload = json.encodeToString(BackupFile.serializer(), backup)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Cannot open output file")
            BackupStats(
                envelopes = backup.envelopes.size,
                expenses = backup.expenses.size,
                cycles = backup.cycles.size,
            )
        }
    }

    suspend fun exportToJsonString(): String = withContext(Dispatchers.IO) {
        json.encodeToString(BackupFile.serializer(), readAll())
    }

    suspend fun restoreFrom(uri: Uri): Result<BackupStats> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Cannot open input file")
            restoreJson(payload)
        }
    }

    suspend fun restoreJson(payload: String): BackupStats = withContext(Dispatchers.IO) {
        val backup = try {
            json.decodeFromString(BackupFile.serializer(), payload)
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid backup file", error)
        }
        validate(backup)
        // Version 1 backups predate the per-envelope daily-spend flag, so apply the
        // same defaults as MIGRATION_1_2: Savings and Rent/Bills are excluded.
        val envelopes = if (backup.version < 2) {
            backup.envelopes.map { entity ->
                val nonSpendable = entity.icon == "savings" ||
                    entity.name.equals("Savings", ignoreCase = true) ||
                    entity.name.equals("Rent/Bills", ignoreCase = true)
                if (nonSpendable) entity.copy(countsTowardDailySpend = false) else entity
            }
        } else {
            backup.envelopes
        }
        db.withTransaction {
            db.transferDao().clear()
            db.expenseDao().clear()
            db.allocationDao().clear()
            db.monthCycleDao().clear()
            db.envelopeDao().clear()

            if (envelopes.isNotEmpty()) db.envelopeDao().insertAll(envelopes)
            if (backup.cycles.isNotEmpty()) {
                backup.cycles.forEach { db.monthCycleDao().insert(it) }
            }
            if (backup.allocations.isNotEmpty()) db.allocationDao().insertAll(backup.allocations)
            if (backup.expenses.isNotEmpty()) db.expenseDao().insertAll(backup.expenses)
            if (backup.transfers.isNotEmpty()) db.transferDao().insertAll(backup.transfers)
        }
        BackupStats(
            envelopes = backup.envelopes.size,
            expenses = backup.expenses.size,
            cycles = backup.cycles.size,
        )
    }

    private suspend fun readAll(): BackupFile {
        val envelopes = db.envelopeDao().getAll()
        val cycles = db.monthCycleDao().getAll()
        val allocations = db.allocationDao().getAll()
        val expenses = db.expenseDao().getAll()
        val transfers = db.transferDao().getAll()
        return BackupFile(
            exportedAt = Instant.now().toEpochMilli(),
            envelopes = envelopes,
            cycles = cycles,
            allocations = allocations,
            expenses = expenses,
            transfers = transfers,
        )
    }

    private fun validate(backup: BackupFile) {
        require(backup.format == BackupFile.FORMAT) { "Not an EnvelopeX backup" }
        require(backup.version in 1..BackupFile.VERSION) { "Unsupported backup version" }
        require(backup.cycles.map { it.yearMonth }.distinct().size == backup.cycles.size) {
            "Duplicate salary months in backup"
        }
        val envelopeIds = backup.envelopes.map { it.id }.toSet()
        val cycleIds = backup.cycles.map { it.id }.toSet()
        require(backup.allocations.all { it.envelopeId in envelopeIds && it.monthCycleId in cycleIds }) {
            "Backup contains allocations for missing records"
        }
        require(backup.expenses.all { it.envelopeId in envelopeIds && it.monthCycleId in cycleIds }) {
            "Backup contains expenses for missing records"
        }
        require(backup.transfers.all {
            it.fromEnvelopeId in envelopeIds && it.toEnvelopeId in envelopeIds && it.monthCycleId in cycleIds
        }) {
            "Backup contains transfers for missing records"
        }
        require(backup.expenses.all { it.amount > 0 }) { "Backup contains invalid amounts" }
    }

    fun defaultFileName(): String {
        val stamp = java.time.LocalDate.now().toString()
        return "envelopex-backup-$stamp.json"
    }
}
