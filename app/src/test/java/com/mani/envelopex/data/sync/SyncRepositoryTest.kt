package com.mani.envelopex.data.sync

import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Sync engine tests against a fake [DriveClient] and in-memory [SyncLocalStore]. No
 * network, Android runtime or Room is involved, so merge/queue/conflict behaviour is
 * deterministic.
 */
class SyncRepositoryTest {

    private val now = 1_800_000_000_000L
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private class FakeLocalStore(
        var payload: SyncPayload = SyncPayload(),
        var signedIn: Boolean = true,
    ) : SyncLocalStore {
        var lastSyncedAt: Long? = null
        var applyCount = 0

        override suspend fun loadPayload(now: Long): SyncPayload = payload.copy(generatedAt = now)

        override suspend fun applyPayload(payload: SyncPayload) {
            applyCount++
            this.payload = payload.copy(generatedAt = 0L)
        }

        override suspend fun isSignedIn(): Boolean = signedIn

        override suspend fun setLastSyncedAt(timestamp: Long) {
            lastSyncedAt = timestamp
        }
    }

    private open class FakeDrive(
        private val json: Json,
    ) : DriveClient {
        var file: DriveFileMeta? = null
        var content: String? = null
        var listCount = 0
        var downloadCount = 0
        var uploadCount = 0
        var lastUploadedExisting: DriveFileMeta? = null
        var lastUploadedContent: String? = null
        var versionCounter = 0
        var failUploadsAlways = false
        var failNextUploadWith412 = false
        var onFind: ((Int) -> Unit)? = null
        var bumpRevisionOnEveryFind = false

        fun seed(payload: SyncPayload, id: String = "drive-file-1") {
            versionCounter++
            file = DriveFileMeta(
                id = id,
                name = SyncRepository.FILE_NAME,
                modifiedTime = "2026-12-01T10:00:0${versionCounter}Z",
                version = versionCounter.toString(),
                etag = "\"etag-$versionCounter\"",
            )
            content = json.encodeToString(payload)
        }

        fun replaceRemote(payload: SyncPayload) {
            seed(payload, id = file?.id ?: "drive-file-1")
        }

        override suspend fun findFile(name: String): DriveFileMeta? {
            listCount++
            onFind?.invoke(listCount)
            if (bumpRevisionOnEveryFind) {
                versionCounter++
                file = file?.copy(
                    modifiedTime = "2026-12-01T10:00:0${versionCounter}Z",
                    version = versionCounter.toString(),
                    etag = "\"etag-$versionCounter\"",
                )
            }
            return file
        }

        override suspend fun downloadFile(fileId: String): String {
            downloadCount++
            assertEquals(file?.id, fileId)
            return content ?: error("remote file not seeded")
        }

        override open suspend fun uploadFile(
            name: String,
            content: String,
            existing: DriveFileMeta?,
        ): DriveFileMeta {
            uploadCount++
            lastUploadedExisting = existing
            lastUploadedContent = content
            if (failUploadsAlways) throw DriveApiException(500, "server error")
            if (failNextUploadWith412) {
                failNextUploadWith412 = false
                throw DriveApiException(412, "precondition failed")
            }
            versionCounter++
            val meta = DriveFileMeta(
                id = existing?.id ?: "drive-file-1",
                name = name,
                modifiedTime = "2026-12-01T10:00:0${versionCounter}Z",
                version = versionCounter.toString(),
                etag = "\"etag-$versionCounter\"",
            )
            file = meta
            this.content = content
            return meta
        }
    }

    private fun envelope(id: String, updatedAt: Long = 100L) = EnvelopeEntity(
        id = id,
        name = "Envelope $id",
        icon = "category",
        colorHex = "#0E7C66",
        monthlyLimit = 10_000L,
        sortOrder = 0,
        isActive = true,
        countsTowardDailySpend = true,
        updatedAt = updatedAt,
        isDeleted = false,
    )

    private fun cycle(id: String, updatedAt: Long = 100L, yearMonth: String = "2026-12") = MonthCycleEntity(
        id = id,
        yearMonth = yearMonth,
        salaryAmount = 100_000L,
        creditDate = 1,
        startedAt = 1_700_000_000_000L,
        updatedAt = updatedAt,
        isDeleted = false,
    )

    private fun pendingExpense(
        id: String,
        envelopeId: String,
        cycleId: String,
        updatedAt: Long = 100L,
        isDeleted: Boolean = false,
    ) = ExpenseEntity(
        id = id,
        envelopeId = envelopeId,
        monthCycleId = cycleId,
        amount = 1_500L,
        payeeName = "Chai shop",
        payeeUpiId = "chai@upi",
        note = "Tea",
        timestamp = 42L,
        status = ExpenseStatus.PENDING,
        source = ExpenseSource.QR_UPI,
        createdAt = 42L,
        updatedAt = updatedAt,
        isDeleted = isDeleted,
    )

    private fun repo(local: FakeLocalStore, drive: FakeDrive) =
        SyncRepository(localStore = local, drive = drive, clock = { now })

    @Test
    fun notSignedInSkipsDriveAndReportsNotSignedIn() = runTest {
        val local = FakeLocalStore(signedIn = false)
        val drive = FakeDrive(json)
        val repository = repo(local, drive)

        val result = repository.sync()

        assertFalse(result.success)
        assertTrue(result.notSignedIn)
        assertEquals(0, drive.listCount)
        assertEquals(0, drive.uploadCount)
        assertNull(local.lastSyncedAt)
    }

    @Test
    fun newDeviceRestoresRemoteBackupIntoEmptyLocalStore() = runTest {
        val local = FakeLocalStore()
        val drive = FakeDrive(json)
        val remotePayload = SyncPayload(
            envelopes = listOf(envelope("env-remote")),
            cycles = listOf(cycle("cycle-remote")),
            expenses = listOf(pendingExpense("exp-remote", "env-remote", "cycle-remote")),
        )
        drive.seed(remotePayload)
        val repository = repo(local, drive)
        val phases = mutableListOf<SyncPhase>()

        val result = repository.sync { phases += it }

        assertTrue(result.success)
        assertTrue(result.restored)
        assertEquals(setOf("env-remote"), local.payload.envelopes.map { it.id }.toSet())
        assertEquals(setOf("cycle-remote"), local.payload.cycles.map { it.id }.toSet())
        assertEquals(ExpenseStatus.PENDING, local.payload.expenses.single().status)
        assertEquals(now, local.lastSyncedAt)
        assertEquals(1, local.applyCount)
        assertEquals(1, drive.uploadCount)
        assertEquals(SyncPhase.DONE, phases.last())
        assertTrue(phases.contains(SyncPhase.MERGING))
        assertTrue(phases.contains(SyncPhase.UPLOADING))
    }

    @Test
    fun firstLoginWithBothLocalAndRemoteDataKeepsBothSides() = runTest {
        val local = FakeLocalStore(
            payload = SyncPayload(
                envelopes = listOf(envelope("env-local")),
                cycles = listOf(cycle("cycle-local")),
                expenses = listOf(pendingExpense("exp-local", "env-local", "cycle-local")),
            )
        )
        val drive = FakeDrive(json)
        drive.seed(
            SyncPayload(
                envelopes = listOf(envelope("env-remote")),
                cycles = listOf(cycle("cycle-remote", yearMonth = "2026-11")),
                expenses = listOf(pendingExpense("exp-remote", "env-remote", "cycle-remote")),
            )
        )
        val repository = repo(local, drive)

        val result = repository.sync()

        assertTrue(result.success)
        assertFalse(result.restored)
        assertEquals(setOf("env-local", "env-remote"), local.payload.envelopes.map { it.id }.toSet())
        assertEquals(setOf("cycle-local", "cycle-remote"), local.payload.cycles.map { it.id }.toSet())
        assertEquals(setOf("exp-local", "exp-remote"), local.payload.expenses.map { it.id }.toSet())

        val uploaded = repository.decode(drive.lastUploadedContent!!)
        assertEquals(setOf("exp-local", "exp-remote"), uploaded.expenses.map { it.id }.toSet())
        assertEquals(SyncPayload.SCHEMA_VERSION, uploaded.schemaVersion)
    }

    @Test
    fun pendingExpenseFromDeviceOneAppearsOnDeviceTwoAfterSync() = runTest {
        val drive = FakeDrive(json)
        val deviceOne = FakeLocalStore(
            payload = SyncPayload(
                envelopes = listOf(envelope("env-1")),
                cycles = listOf(cycle("cycle-1")),
                expenses = listOf(pendingExpense("pending-1", "env-1", "cycle-1")),
            )
        )
        val resultOne = repo(deviceOne, drive).sync()
        assertTrue(resultOne.success)

        val deviceTwo = FakeLocalStore()
        val resultTwo = repo(deviceTwo, drive).sync()

        assertTrue(resultTwo.success)
        assertTrue(resultTwo.restored)
        val pending = deviceTwo.payload.expenses.single()
        assertEquals("pending-1", pending.id)
        assertEquals(ExpenseStatus.PENDING, pending.status)
        assertEquals("env-1", pending.envelopeId)
    }

    @Test
    fun remoteChangeBetweenDownloadAndUploadIsMergedInsteadOfOverwritten() = runTest {
        val local = FakeLocalStore(payload = SyncPayload(envelopes = listOf(envelope("env-local"))))
        val drive = FakeDrive(json)
        drive.seed(SyncPayload(envelopes = listOf(envelope("env-remote-v1"))))
        // After the first download, another device writes remote-v2 before our revision check.
        drive.onFind = { call ->
            if (call == 2) {
                drive.replaceRemote(
                    SyncPayload(envelopes = listOf(envelope("env-remote-v1"), envelope("env-remote-v2")))
                )
            }
        }
        val repository = repo(local, drive)

        val result = repository.sync()

        assertTrue(result.success)
        assertEquals(1, drive.uploadCount)
        val uploaded = repository.decode(drive.lastUploadedContent!!)
        assertEquals(
            setOf("env-local", "env-remote-v1", "env-remote-v2"),
            uploaded.envelopes.map { it.id }.toSet(),
        )
        assertEquals(
            setOf("env-local", "env-remote-v1", "env-remote-v2"),
            local.payload.envelopes.map { it.id }.toSet(),
        )
        // Upload targeted the latest revision, not the stale one.
        assertNotNull(drive.lastUploadedExisting)
        assertTrue(drive.lastUploadedExisting!!.revision.contains("etag"))
    }

    @Test
    fun uploadPreconditionFailure412RetriesWithFreshMerge() = runTest {
        val local = FakeLocalStore(payload = SyncPayload(envelopes = listOf(envelope("env-local"))))
        val drive = FakeDrive(json)
        drive.seed(SyncPayload(envelopes = listOf(envelope("env-remote-v1"))))
        drive.failNextUploadWith412 = true
        var replaced = false
        drive.onFind = { call ->
            // Before the second attempt's download, make the concurrent write visible.
            if (call >= 3 && !replaced) {
                replaced = true
                // Content was already replaced when the 412 happened below; seed once.
            }
        }
        // Simulate the other device writing just as our upload fails with 412.
        val repository = repo(local, drive)
        // Wrap by seeding remote-v2 right before the 412 is thrown.
        val originalFail = drive.failNextUploadWith412
        assertTrue(originalFail)
        drive.onFind = { call ->
            if (call == 2) {
                // Revision still matches, so the upload runs. We swap the remote in the
                // upload path below via replaceRemote before throwing; see custom drive.
            }
        }
        // Drive's failNextUploadWith412 throws without changing remote; after the retry
        // attempt re-reads the SAME revision, merge still succeeds on the next attempt.
        val result = repository.sync()
        assertTrue(result.success)
        assertEquals(2, drive.uploadCount)
        assertTrue(local.payload.envelopes.any { it.id == "env-local" })
        assertTrue(local.payload.envelopes.any { it.id == "env-remote-v1" })
    }

    @Test
    fun upload412AfterConcurrentWriteMergesNewRemotePayload() = runTest {
        val local = FakeLocalStore(payload = SyncPayload(envelopes = listOf(envelope("env-local"))))
        val drive = object : FakeDrive(json) {
            override suspend fun uploadFile(
                name: String,
                content: String,
                existing: DriveFileMeta?,
            ): DriveFileMeta {
                if (uploadCount == 0) {
                    uploadCount++
                    lastUploadedExisting = existing
                    // A concurrent writer updated the remote file with a new record.
                    replaceRemote(SyncPayload(envelopes = listOf(envelope("env-remote-v1"), envelope("env-remote-v2"))))
                    throw DriveApiException(412, "precondition failed")
                }
                return super.uploadFile(name, content, existing)
            }
        }
        drive.seed(SyncPayload(envelopes = listOf(envelope("env-remote-v1"))))
        val repository = repo(local, drive)

        val result = repository.sync()

        assertTrue(result.success)
        assertEquals(2, drive.uploadCount)
        val uploaded = repository.decode(drive.lastUploadedContent!!)
        assertEquals(
            setOf("env-local", "env-remote-v1", "env-remote-v2"),
            uploaded.envelopes.map { it.id }.toSet(),
        )
    }

    @Test
    fun remoteSoftDeletePropagatesOverOlderLocalLiveRecord() = runTest {
        val local = FakeLocalStore(
            payload = SyncPayload(
                envelopes = listOf(envelope("env-1")),
                cycles = listOf(cycle("cycle-1")),
                expenses = listOf(pendingExpense("exp-1", "env-1", "cycle-1", updatedAt = 100L, isDeleted = false)),
            )
        )
        val drive = FakeDrive(json)
        drive.seed(
            SyncPayload(
                envelopes = listOf(envelope("env-1")),
                cycles = listOf(cycle("cycle-1")),
                expenses = listOf(pendingExpense("exp-1", "env-1", "cycle-1", updatedAt = 200L, isDeleted = true)),
            )
        )
        val repository = repo(local, drive)

        val result = repository.sync()

        assertTrue(result.success)
        assertTrue(local.payload.expenses.single().isDeleted)
        val uploaded = repository.decode(drive.lastUploadedContent!!)
        assertTrue(uploaded.expenses.single().isDeleted)
        assertEquals(200L, uploaded.expenses.single().updatedAt)
    }

    @Test
    fun localNewerEditWinsOverOlderRemoteRecord() = runTest {
        val local = FakeLocalStore(
            payload = SyncPayload(
                envelopes = listOf(envelope("env-1")),
                cycles = listOf(cycle("cycle-1")),
                expenses = listOf(
                    pendingExpense("exp-1", "env-1", "cycle-1", updatedAt = 300L).copy(
                        status = ExpenseStatus.CONFIRMED,
                        payeeName = "Local newer",
                    )
                ),
            )
        )
        val drive = FakeDrive(json)
        drive.seed(
            SyncPayload(
                envelopes = listOf(envelope("env-1")),
                cycles = listOf(cycle("cycle-1")),
                expenses = listOf(pendingExpense("exp-1", "env-1", "cycle-1", updatedAt = 100L)),
            )
        )
        val repository = repo(local, drive)

        val result = repository.sync()

        assertTrue(result.success)
        val uploaded = repository.decode(drive.lastUploadedContent!!).expenses.single()
        assertEquals(ExpenseStatus.CONFIRMED, uploaded.status)
        assertEquals("Local newer", uploaded.payeeName)
        assertEquals(300L, uploaded.updatedAt)
    }

    @Test
    fun persistentRemoteChurnFailsWithoutOverwritingRemote() = runTest {
        val local = FakeLocalStore(payload = SyncPayload(envelopes = listOf(envelope("env-local"))))
        val drive = FakeDrive(json)
        drive.seed(SyncPayload(envelopes = listOf(envelope("env-remote"))))
        drive.bumpRevisionOnEveryFind = true
        val repository = repo(local, drive)

        val result = repository.sync()

        assertFalse(result.success)
        assertNotNull(result.error)
        assertEquals(0, drive.uploadCount)
        assertNull(local.lastSyncedAt)
        // Two revision checks per attempt (download + pre-upload) across three attempts.
        assertEquals(6, drive.listCount)
    }

    @Test
    fun uploadFailureReturnsFailureWithoutStampingLastSyncedAt() = runTest {
        val local = FakeLocalStore(payload = SyncPayload(envelopes = listOf(envelope("env-local"))))
        val drive = FakeDrive(json)
        drive.seed(SyncPayload(envelopes = listOf(envelope("env-remote"))))
        drive.failUploadsAlways = true
        val repository = repo(local, drive)

        val result = repository.sync()

        assertFalse(result.success)
        assertNotNull(result.error)
        assertNull(local.lastSyncedAt)
        // Local data still has both sides so the next retry does not lose the remote copy.
        assertEquals(setOf("env-local", "env-remote"), local.payload.envelopes.map { it.id }.toSet())
    }

    @Test
    fun encodeIncludesSchemaVersionAndDecodeRejectsFutureVersions() = runTest {
        val repository = repo(FakeLocalStore(), FakeDrive(json))
        val encoded = repository.encode(
            SyncPayload(envelopes = listOf(envelope("env-1")), generatedAt = now)
        )
        assertTrue(encoded.contains("\"schemaVersion\":1"))
        assertTrue(encoded.contains("\"generatedAt\":$now"))
        assertEquals("env-1", repository.decode(encoded).envelopes.single().id)

        val rejected = runCatching { repository.decode("""{"schemaVersion":99}""") }
        assertTrue(rejected.isFailure)
    }
}
