package com.mani.envelopex.data.sync

import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import kotlinx.serialization.Serializable

/**
 * Optional user settings synced alongside the ledger. appLockEnabled is deliberately
 * device-local for security and is never uploaded.
 */
@Serializable
data class SyncedSettings(
    val themeMode: String = "SYSTEM",
    val dynamicColor: Boolean = true,
    val rolloverRule: String = "CARRY",
    val creditDay: Int = 1,
    val updatedAt: Long = 0L,
)

/**
 * The single versioned JSON document stored in the user's Google Drive App Data folder.
 * Balances are never stored anywhere: every device recomputes them from these records.
 */
@Serializable
data class SyncPayload(
    val schemaVersion: Int = SCHEMA_VERSION,
    val generatedAt: Long = 0L,
    val envelopes: List<EnvelopeEntity> = emptyList(),
    val cycles: List<MonthCycleEntity> = emptyList(),
    val allocations: List<EnvelopeAllocationEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val transfers: List<TransferEntity> = emptyList(),
    val settings: SyncedSettings? = null,
) {
    fun hasLedgerData(): Boolean =
        envelopes.isNotEmpty() || cycles.isNotEmpty() || allocations.isNotEmpty() ||
            expenses.isNotEmpty() || transfers.isNotEmpty()

    fun isEmptyLedger(): Boolean = !hasLedgerData()

    companion object {
        const val SCHEMA_VERSION = 1
    }
}

enum class SyncPhase { IDLE, DOWNLOADING, MERGING, UPLOADING, DONE }

data class SyncStatus(
    val syncing: Boolean = false,
    val phase: SyncPhase = SyncPhase.IDLE,
    val lastSyncedAt: Long? = null,
    val error: String? = null,
)

data class SyncResult(
    val success: Boolean,
    val notSignedIn: Boolean = false,
    val restored: Boolean = false,
    val error: String? = null,
)

data class DriveFileMeta(
    val id: String,
    val name: String,
    val modifiedTime: String?,
    val version: String? = null,
    val etag: String? = null,
) {
    /** Revision token used to detect that the remote file changed since we read it. */
    val revision: String
        get() = listOfNotNull(id, version, modifiedTime, etag).joinToString("|")
}
