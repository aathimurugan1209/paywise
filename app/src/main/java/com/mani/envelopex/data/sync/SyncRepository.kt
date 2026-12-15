package com.mani.envelopex.data.sync

import androidx.room.withTransaction
import com.mani.envelopex.data.db.EnvelopeXDatabase
import com.mani.envelopex.data.preferences.PreferencesRepository
import com.mani.envelopex.data.preferences.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Local source of truth for the sync engine. Room + DataStore back the real
 * implementation; unit tests substitute an in-memory fake so the merge/queue/conflict
 * logic can be exercised with a fake [DriveClient] and no Android runtime.
 */
interface SyncLocalStore {
    suspend fun loadPayload(now: Long): SyncPayload
    suspend fun applyPayload(payload: SyncPayload)
    suspend fun isSignedIn(): Boolean
    suspend fun setLastSyncedAt(timestamp: Long)
}

class RoomSyncLocalStore(
    private val db: EnvelopeXDatabase,
    private val preferences: PreferencesRepository,
) : SyncLocalStore {

    override suspend fun loadPayload(now: Long): SyncPayload {
        val prefs = preferences.preferences.first()
        return SyncPayload(
            schemaVersion = SyncPayload.SCHEMA_VERSION,
            generatedAt = now,
            envelopes = db.envelopeDao().getAllIncludingDeleted(),
            cycles = db.monthCycleDao().getAllIncludingDeleted(),
            allocations = db.allocationDao().getAllIncludingDeleted(),
            expenses = db.expenseDao().getAllIncludingDeleted(),
            transfers = db.transferDao().getAllIncludingDeleted(),
            settings = prefs.toSyncedSettings(),
        )
    }

    override suspend fun applyPayload(payload: SyncPayload) {
        db.withTransaction {
            // A merge may resolve two offline cycles for the same yearMonth to one
            // winner and remap every child row to it. Remove the local losing cycle first
            // (its children cascade away, then are re-inserted below under the winner id)
            // so the unique yearMonth index cannot reject the winner's UUID.
            val winnerByMonth = payload.cycles.associate { it.yearMonth to it.id }
            if (winnerByMonth.isNotEmpty()) {
                db.monthCycleDao().getAllIncludingDeleted().forEach { localCycle ->
                    val winnerId = winnerByMonth[localCycle.yearMonth]
                    if (winnerId != null && winnerId != localCycle.id) {
                        db.monthCycleDao().hardDelete(localCycle.id)
                    }
                }
            }
            if (payload.envelopes.isNotEmpty()) db.envelopeDao().upsertAll(payload.envelopes)
            if (payload.cycles.isNotEmpty()) db.monthCycleDao().upsertAll(payload.cycles)
            if (payload.allocations.isNotEmpty()) {
                db.allocationDao().upsertAll(payload.allocations)
            }
            if (payload.expenses.isNotEmpty()) db.expenseDao().upsertAll(payload.expenses)
            if (payload.transfers.isNotEmpty()) db.transferDao().upsertAll(payload.transfers)
        }
        val settings = payload.settings
        if (settings != null) {
            val current = preferences.preferences.first()
            if (settings.updatedAt > current.settingsUpdatedAt) {
                preferences.applySyncedSettings(settings)
            }
        }
    }

    override suspend fun isSignedIn(): Boolean = preferences.preferences.first().isSignedIn

    override suspend fun setLastSyncedAt(timestamp: Long) = preferences.setLastSyncedAt(timestamp)
}

/**
 * Two-way sync with the single JSON file in the user's Drive App Data folder.
 *
 * Algorithm (Room stays the source of truth):
 *  1. download remote metadata + JSON (if any);
 *  2. read all local rows INCLUDING tombstones;
 *  3. merge per UUID by updatedAt (deletions included, records present on only one side
 *     kept, so two devices never discard each other's work);
 *  4. re-check the remote modifiedTime/version/etag before writing, merging again on
 *     conflict, and send If-Match on update so a concurrent writer is never overwritten;
 *  5. apply the merged payload to Room and upload the merged JSON.
 */
class SyncRepository(
    private val localStore: SyncLocalStore,
    private val drive: DriveClient,
    private val clock: () -> Long = { System.currentTimeMillis() },
) {
    constructor(
        db: EnvelopeXDatabase,
        preferences: PreferencesRepository,
        drive: DriveClient,
        clock: () -> Long = { System.currentTimeMillis() },
    ) : this(RoomSyncLocalStore(db, preferences), drive, clock)

    private val mutex = Mutex()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    suspend fun isSignedIn(): Boolean = localStore.isSignedIn()

    fun encode(payload: SyncPayload): String = json.encodeToString(payload)

    fun decode(raw: String): SyncPayload {
        val payload = json.decodeFromString(SyncPayload.serializer(), raw)
        require(payload.schemaVersion in 1..SyncPayload.SCHEMA_VERSION) {
            "Unsupported sync schemaVersion ${payload.schemaVersion}"
        }
        return payload
    }

    suspend fun sync(
        onPhase: (SyncPhase) -> Unit = {},
    ): SyncResult {
        if (!localStore.isSignedIn()) {
            onPhase(SyncPhase.IDLE)
            return SyncResult(success = false, notSignedIn = true)
        }
        return mutex.withLock {
            _status.value = _status.value.copy(
                syncing = true,
                phase = SyncPhase.DOWNLOADING,
                error = null,
            )
            try {
                var lastError = "Remote file kept changing; please retry"
                repeat(MAX_ATTEMPTS) { attempt ->
                    onPhase(SyncPhase.DOWNLOADING)
                    _status.value = _status.value.copy(phase = SyncPhase.DOWNLOADING)
                    val remoteMeta = drive.findFile(FILE_NAME)
                    val remotePayload = if (remoteMeta != null) {
                        decode(drive.downloadFile(remoteMeta.id))
                    } else {
                        null
                    }

                    onPhase(SyncPhase.MERGING)
                    _status.value = _status.value.copy(phase = SyncPhase.MERGING)
                    val local = localStore.loadPayload(clock())
                    val localWasEmpty = local.isEmptyLedger()
                    val merged = SyncMerger.merge(local, remotePayload)

                    // Compare the remote revision with the one we downloaded. If another
                    // device wrote in the meantime, merge again instead of overwriting it.
                    val latestMeta = drive.findFile(FILE_NAME)
                    if (!sameRevision(remoteMeta, latestMeta)) {
                        lastError = "Remote file changed while syncing; merging again"
                        return@repeat
                    }

                    localStore.applyPayload(merged)

                    onPhase(SyncPhase.UPLOADING)
                    _status.value = _status.value.copy(phase = SyncPhase.UPLOADING)
                    val uploadMeta = try {
                        drive.uploadFile(
                            name = FILE_NAME,
                            content = encode(merged.copy(generatedAt = clock())),
                            existing = remoteMeta,
                        )
                    } catch (error: DriveApiException) {
                        // If-Match failed: a newer remote revision exists. Loop and merge it.
                        if (error.statusCode == 412 && attempt < MAX_ATTEMPTS - 1) {
                            lastError = "Remote file changed during upload; merging again"
                            return@repeat
                        }
                        throw error
                    }
                    check(uploadMeta.id.isNotBlank()) { "Drive upload returned no file id" }
                    val now = clock()
                    localStore.setLastSyncedAt(now)
                    onPhase(SyncPhase.DONE)
                    _status.value = SyncStatus(
                        syncing = false,
                        phase = SyncPhase.DONE,
                        lastSyncedAt = now,
                        error = null,
                    )
                    return@withLock SyncResult(
                        success = true,
                        restored = localWasEmpty && remotePayload?.hasLedgerData() == true,
                    )
                }
                _status.value = _status.value.copy(
                    syncing = false,
                    phase = SyncPhase.IDLE,
                    error = lastError,
                )
                SyncResult(success = false, error = lastError)
            } catch (error: Exception) {
                val message = error.message ?: "Sync failed"
                _status.value = _status.value.copy(
                    syncing = false,
                    phase = SyncPhase.IDLE,
                    error = message,
                )
                SyncResult(success = false, error = message)
            }
        }
    }

    private fun sameRevision(first: DriveFileMeta?, second: DriveFileMeta?): Boolean = when {
        first == null && second == null -> true
        first == null || second == null -> false
        else -> first.revision == second.revision
    }

    companion object {
        const val FILE_NAME = "envelopex-sync.json"
        private const val MAX_ATTEMPTS = 3
    }
}

private fun UserPreferences.toSyncedSettings(): SyncedSettings = SyncedSettings(
    themeMode = themeMode.name,
    dynamicColor = dynamicColor,
    rolloverRule = rolloverRule.name,
    creditDay = creditDay,
    updatedAt = settingsUpdatedAt,
)
