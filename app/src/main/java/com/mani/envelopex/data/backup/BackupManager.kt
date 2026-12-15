package com.mani.envelopex.data.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.LegacyIdSets
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import com.mani.envelopex.data.db.UuidMigrationMapper
import com.mani.envelopex.data.sync.SyncTrigger
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.Instant

/**
 * Current backup format (version 3): UUID string ids plus updatedAt/isDeleted on every
 * record. Version 1 and 2 files (numeric auto-increment ids) are still accepted and
 * converted through the same UUID mapping that MIGRATION_2_3 uses.
 */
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
        const val VERSION = 3
    }
}

// ------------------------------------------------------------ legacy backup versions

@Serializable
private data class LegacyBackupFile(
    val format: String = BackupFile.FORMAT,
    val version: Int = 1,
    val exportedAt: Long = 0L,
    val envelopes: List<LegacyEnvelope> = emptyList(),
    val cycles: List<LegacyCycle> = emptyList(),
    val allocations: List<LegacyAllocation> = emptyList(),
    val expenses: List<LegacyExpense> = emptyList(),
    val transfers: List<LegacyTransfer> = emptyList(),
)

@Serializable
private data class LegacyEnvelope(
    val id: Long,
    val name: String,
    val icon: String,
    val colorHex: String,
    val monthlyLimit: Long,
    val sortOrder: Int,
    val isActive: Boolean = true,
    val countsTowardDailySpend: Boolean = true,
)

@Serializable
private data class LegacyCycle(
    val id: Long,
    val yearMonth: String,
    val salaryAmount: Long,
    val creditDate: Int,
    val startedAt: Long,
)

@Serializable
private data class LegacyAllocation(
    val id: Long,
    val monthCycleId: Long,
    val envelopeId: Long,
    val allocatedAmount: Long,
)

@Serializable
private data class LegacyExpense(
    val id: Long,
    val envelopeId: Long,
    val monthCycleId: Long,
    val amount: Long,
    val payeeName: String,
    val payeeUpiId: String? = null,
    val note: String? = null,
    val timestamp: Long,
    val status: String,
    val source: String,
    val upiTxnId: String? = null,
    val responseCode: String? = null,
    val createdAt: Long = 0L,
)

@Serializable
private data class LegacyTransfer(
    val id: Long,
    val fromEnvelopeId: Long,
    val toEnvelopeId: Long,
    val monthCycleId: Long,
    val amount: Long,
    val timestamp: Long,
    val note: String? = null,
)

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
    private val syncTrigger: SyncTrigger = SyncTrigger.None,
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
        val backup = parseBackup(payload)
        validate(backup)
        db.withTransaction {
            db.transferDao().clear()
            db.expenseDao().clear()
            db.allocationDao().clear()
            db.monthCycleDao().clear()
            db.envelopeDao().clear()

            if (backup.envelopes.isNotEmpty()) db.envelopeDao().insertAll(backup.envelopes)
            if (backup.cycles.isNotEmpty()) {
                backup.cycles.forEach { db.monthCycleDao().insert(it) }
            }
            if (backup.allocations.isNotEmpty()) db.allocationDao().insertAll(backup.allocations)
            if (backup.expenses.isNotEmpty()) db.expenseDao().insertAll(backup.expenses)
            if (backup.transfers.isNotEmpty()) db.transferDao().insertAll(backup.transfers)
        }
        // Push the restored data to Drive if the user is signed in.
        syncTrigger.requestSync()
        BackupStats(
            envelopes = backup.envelopes.size,
            expenses = backup.expenses.size,
            cycles = backup.cycles.size,
        )
    }

    private fun parseBackup(payload: String): BackupFile {
        val version = try {
            json.parseToJsonElement(payload).jsonObject["version"]?.jsonPrimitive?.intOrNull ?: 1
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid backup file", error)
        }
        return try {
            if (version >= 3) {
                json.decodeFromString(BackupFile.serializer(), payload)
            } else {
                val legacy = json.decodeFromString(LegacyBackupFile.serializer(), payload)
                convertLegacy(legacy)
            }
        } catch (error: IllegalArgumentException) {
            throw error
        } catch (error: Exception) {
            throw IllegalArgumentException("Invalid backup file", error)
        }
    }

    private fun convertLegacy(legacy: LegacyBackupFile): BackupFile {
        try {
            val mapping = UuidMigrationMapper.map(
                LegacyIdSets(
                    envelopes = legacy.envelopes.map { it.id },
                    cycles = legacy.cycles.map { it.id },
                    allocations = legacy.allocations.map { it.id },
                    expenses = legacy.expenses.map { it.id },
                    transfers = legacy.transfers.map { it.id },
                )
            )
            val now = legacy.exportedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            val envelopes = legacy.envelopes.map { entity ->
                // Version 1 backups predate countsTowardDailySpend: apply the same
                // defaults as MIGRATION_1_2 (Savings and Rent/Bills are excluded).
                val nonSpendable = legacy.version < 2 && (
                    entity.icon == "savings" ||
                        entity.name.equals("Savings", ignoreCase = true) ||
                        entity.name.equals("Rent/Bills", ignoreCase = true)
                    )
                EnvelopeEntity(
                    id = mapping.envelopes.getValue(entity.id),
                    name = entity.name,
                    icon = entity.icon,
                    colorHex = entity.colorHex,
                    monthlyLimit = entity.monthlyLimit,
                    sortOrder = entity.sortOrder,
                    isActive = entity.isActive,
                    countsTowardDailySpend = if (nonSpendable) false else entity.countsTowardDailySpend,
                    updatedAt = now,
                    isDeleted = false,
                )
            }
            val cycles = legacy.cycles.map { entity ->
                MonthCycleEntity(
                    id = mapping.cycles.getValue(entity.id),
                    yearMonth = entity.yearMonth,
                    salaryAmount = entity.salaryAmount,
                    creditDate = entity.creditDate,
                    startedAt = entity.startedAt,
                    updatedAt = now,
                    isDeleted = false,
                )
            }
            val allocations = legacy.allocations.map { entity ->
                EnvelopeAllocationEntity(
                    id = mapping.allocations.getValue(entity.id),
                    monthCycleId = mapping.cycles.getValue(entity.monthCycleId),
                    envelopeId = mapping.envelopes.getValue(entity.envelopeId),
                    allocatedAmount = entity.allocatedAmount,
                    updatedAt = now,
                    isDeleted = false,
                )
            }
            val expenses = legacy.expenses.map { entity ->
                ExpenseEntity(
                    id = mapping.expenses.getValue(entity.id),
                    envelopeId = mapping.envelopes.getValue(entity.envelopeId),
                    monthCycleId = mapping.cycles.getValue(entity.monthCycleId),
                    amount = entity.amount,
                    payeeName = entity.payeeName,
                    payeeUpiId = entity.payeeUpiId,
                    note = entity.note,
                    timestamp = entity.timestamp,
                    status = ExpenseStatus.valueOf(entity.status),
                    source = ExpenseSource.valueOf(entity.source),
                    upiTxnId = entity.upiTxnId,
                    responseCode = entity.responseCode,
                    createdAt = entity.createdAt.takeIf { it > 0L } ?: entity.timestamp,
                    updatedAt = now,
                    isDeleted = false,
                )
            }
            val transfers = legacy.transfers.map { entity ->
                TransferEntity(
                    id = mapping.transfers.getValue(entity.id),
                    fromEnvelopeId = mapping.envelopes.getValue(entity.fromEnvelopeId),
                    toEnvelopeId = mapping.envelopes.getValue(entity.toEnvelopeId),
                    monthCycleId = mapping.cycles.getValue(entity.monthCycleId),
                    amount = entity.amount,
                    timestamp = entity.timestamp,
                    note = entity.note,
                    updatedAt = now,
                    isDeleted = false,
                )
            }
            return BackupFile(
                format = legacy.format,
                version = BackupFile.VERSION,
                exportedAt = legacy.exportedAt,
                envelopes = envelopes,
                cycles = cycles,
                allocations = allocations,
                expenses = expenses,
                transfers = transfers,
            )
        } catch (error: Exception) {
            throw IllegalArgumentException("Backup contains references to missing records", error)
        }
    }

    private suspend fun readAll(): BackupFile {
        // Include tombstones so a restored backup cannot resurrect records deleted on
        // another synced device (and the restored file is a faithful copy of Room).
        val envelopes = db.envelopeDao().getAllIncludingDeleted()
        val cycles = db.monthCycleDao().getAllIncludingDeleted()
        val allocations = db.allocationDao().getAllIncludingDeleted()
        val expenses = db.expenseDao().getAllIncludingDeleted()
        val transfers = db.transferDao().getAllIncludingDeleted()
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
