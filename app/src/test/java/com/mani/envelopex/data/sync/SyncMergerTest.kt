package com.mani.envelopex.data.sync

import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergerTest {

    private fun envelope(
        id: String,
        updatedAt: Long,
        isDeleted: Boolean = false,
        name: String = "Envelope $id",
    ) = EnvelopeEntity(
        id = id,
        name = name,
        icon = "category",
        colorHex = "#0E7C66",
        monthlyLimit = 10_000L,
        sortOrder = 0,
        isActive = true,
        countsTowardDailySpend = true,
        updatedAt = updatedAt,
        isDeleted = isDeleted,
    )

    private fun cycle(
        id: String,
        updatedAt: Long,
        isDeleted: Boolean = false,
        yearMonth: String = "2026-12",
    ) = MonthCycleEntity(
        id = id,
        yearMonth = yearMonth,
        salaryAmount = 100_000L,
        creditDate = 1,
        startedAt = 1_700_000_000_000L,
        updatedAt = updatedAt,
        isDeleted = isDeleted,
    )

    private fun expense(
        id: String,
        updatedAt: Long,
        isDeleted: Boolean = false,
        status: ExpenseStatus = ExpenseStatus.PENDING,
        amount: Long = 1_500L,
        payeeName: String = "Payee",
    ) = ExpenseEntity(
        id = id,
        envelopeId = "env-1",
        monthCycleId = "cycle-1",
        amount = amount,
        payeeName = payeeName,
        payeeUpiId = "payee@upi",
        note = null,
        timestamp = 42L,
        status = status,
        source = ExpenseSource.QR_UPI,
        createdAt = 42L,
        updatedAt = updatedAt,
        isDeleted = isDeleted,
    )

    private fun allocation(
        id: String,
        cycleId: String = "cycle-1",
        envelopeId: String = "env-1",
        amount: Long = 5_000L,
        updatedAt: Long,
        isDeleted: Boolean = false,
    ) = EnvelopeAllocationEntity(
        id = id,
        monthCycleId = cycleId,
        envelopeId = envelopeId,
        allocatedAmount = amount,
        updatedAt = updatedAt,
        isDeleted = isDeleted,
    )

    @Test
    fun recordsPresentOnOnlyOneSideAreBothKept() {
        val local = SyncPayload(
            envelopes = listOf(envelope("local-env", updatedAt = 10)),
            expenses = listOf(expense("local-exp", updatedAt = 10)),
        )
        val remote = SyncPayload(
            envelopes = listOf(envelope("remote-env", updatedAt = 20)),
            expenses = listOf(expense("remote-exp", updatedAt = 20)),
        )

        val merged = SyncMerger.merge(local, remote)

        assertEquals(setOf("local-env", "remote-env"), merged.envelopes.map { it.id }.toSet())
        assertEquals(setOf("local-exp", "remote-exp"), merged.expenses.map { it.id }.toSet())
    }

    @Test
    fun newerUpdatedAtWinsRegardlessOfSide() {
        val older = expense("e1", updatedAt = 100, amount = 1_000L, payeeName = "Old")
        val newer = expense("e1", updatedAt = 200, amount = 2_000L, payeeName = "New")

        assertEquals(newer, SyncMerger.merge(SyncPayload(expenses = listOf(older)), SyncPayload(expenses = listOf(newer))).expenses.single())
        assertEquals(newer, SyncMerger.merge(SyncPayload(expenses = listOf(newer)), SyncPayload(expenses = listOf(older))).expenses.single())
    }

    @Test
    fun softDeleteTombstoneWinsWhenNewerOrAtTheSameTimestamp() {
        val live = expense("e1", updatedAt = 100, isDeleted = false)
        val deletedSameTime = expense("e1", updatedAt = 100, isDeleted = true)
        val deletedLater = expense("e1", updatedAt = 200, isDeleted = true)

        val sameTime = SyncMerger.merge(
            SyncPayload(expenses = listOf(live)),
            SyncPayload(expenses = listOf(deletedSameTime)),
        ).expenses.single()
        assertTrue(sameTime.isDeleted)

        val later = SyncMerger.merge(
            SyncPayload(expenses = listOf(live)),
            SyncPayload(expenses = listOf(deletedLater)),
        ).expenses.single()
        assertTrue(later.isDeleted)
        assertEquals(200L, later.updatedAt)

        // Symmetric: deletion still wins if it arrived from the local side.
        val reversed = SyncMerger.merge(
            SyncPayload(expenses = listOf(deletedLater)),
            SyncPayload(expenses = listOf(live)),
        ).expenses.single()
        assertTrue(reversed.isDeleted)
    }

    @Test
    fun editNewerThanDeletionResurrectsRecord() {
        val deleted = expense("e1", updatedAt = 100, isDeleted = true)
        val editedLater = expense("e1", updatedAt = 300, isDeleted = false, status = ExpenseStatus.CONFIRMED)

        val merged = SyncMerger.merge(
            SyncPayload(expenses = listOf(editedLater)),
            SyncPayload(expenses = listOf(deleted)),
        ).expenses.single()

        assertFalse(merged.isDeleted)
        assertEquals(ExpenseStatus.CONFIRMED, merged.status)
        assertEquals(300L, merged.updatedAt)
    }

    @Test
    fun mergeIsCommutativeAndIdempotent() {
        val local = SyncPayload(
            envelopes = listOf(envelope("env-a", updatedAt = 10), envelope("env-b", updatedAt = 30, name = "Local B")),
            cycles = listOf(cycle("cycle-1", updatedAt = 10)),
            allocations = listOf(allocation("alloc-1", updatedAt = 10)),
            expenses = listOf(
                expense("exp-a", updatedAt = 50, isDeleted = true),
                expense("exp-b", updatedAt = 40, amount = 4_000L),
            ),
            settings = SyncedSettings(themeMode = "DARK", updatedAt = 12),
        )
        val remote = SyncPayload(
            envelopes = listOf(envelope("env-b", updatedAt = 20, name = "Remote B"), envelope("env-c", updatedAt = 20)),
            cycles = listOf(cycle("cycle-2", updatedAt = 20, yearMonth = "2027-01")),
            allocations = listOf(allocation("alloc-2", updatedAt = 20)),
            expenses = listOf(
                expense("exp-a", updatedAt = 50, isDeleted = false),
                expense("exp-b", updatedAt = 40, amount = 4_000L, payeeName = "Remote B"),
                expense("exp-c", updatedAt = 60),
            ),
            settings = SyncedSettings(themeMode = "LIGHT", updatedAt = 15),
        )

        val merged = SyncMerger.merge(local, remote)
        val reversed = SyncMerger.merge(remote, local)
        val again = SyncMerger.merge(merged, merged)

        assertEquals(merged, reversed)
        assertEquals(merged, again)
    }

    @Test
    fun duplicateAllocationsForSameCycleAndEnvelopeKeepLastWrite() {
        val first = allocation("alloc-old", amount = 5_000L, updatedAt = 100)
        val second = allocation("alloc-new", amount = 7_000L, updatedAt = 200)

        val merged = SyncMerger.merge(
            SyncPayload(allocations = listOf(first)),
            SyncPayload(allocations = listOf(second)),
        ).allocations

        assertEquals(1, merged.size)
        assertEquals("alloc-new", merged.single().id)
        assertEquals(7_000L, merged.single().allocatedAmount)
    }

    @Test
    fun allocationTombstoneCanWinItsNaturalKey() {
        val live = allocation("alloc-live", amount = 7_000L, updatedAt = 100)
        val deleted = allocation("alloc-deleted", amount = 7_000L, updatedAt = 200, isDeleted = true)

        val merged = SyncMerger.merge(
            SyncPayload(allocations = listOf(live)),
            SyncPayload(allocations = listOf(deleted)),
        ).allocations

        assertEquals(1, merged.size)
        assertTrue(merged.single().isDeleted)
        assertEquals("alloc-deleted", merged.single().id)
    }

    @Test
    fun nextRecordWithNewUuidDoesNotConflictWithDifferentRecord() {
        val merged = SyncMerger.merge(
            SyncPayload(allocations = listOf(allocation("alloc-1", cycleId = "cycle-1", updatedAt = 10))),
            SyncPayload(allocations = listOf(allocation("alloc-2", cycleId = "cycle-2", updatedAt = 20))),
        ).allocations

        assertEquals(2, merged.size)
    }

    @Test
    fun settingsWithNewerUpdatedAtWinsAndNullLoses() {
        val older = SyncedSettings(themeMode = "LIGHT", updatedAt = 10)
        val newer = SyncedSettings(themeMode = "DARK", updatedAt = 20)

        assertEquals(newer, SyncMerger.merge(SyncPayload(settings = older), SyncPayload(settings = newer)).settings)
        assertEquals(newer, SyncMerger.merge(SyncPayload(settings = newer), SyncPayload(settings = older)).settings)
        assertEquals(newer, SyncMerger.merge(SyncPayload(settings = newer), SyncPayload(settings = null)).settings)
        assertEquals(newer, SyncMerger.merge(SyncPayload(settings = null), SyncPayload(settings = newer)).settings)
        assertNull(SyncMerger.merge(SyncPayload(), SyncPayload()).settings)
    }

    @Test
    fun pendingExpenseFromAnotherDeviceSurvivesMerge() {
        val pending = expense("pending-1", updatedAt = 500, status = ExpenseStatus.PENDING)
        val merged = SyncMerger.merge(
            local = SyncPayload(),
            remote = SyncPayload(expenses = listOf(pending)),
        )
        assertEquals(ExpenseStatus.PENDING, merged.expenses.single().status)
        assertEquals("pending-1", merged.expenses.single().id)
    }

    @Test
    fun cyclesForTheSameYearMonthAreDeduplicatedAndChildrenFollowTheWinner() {
        val cycleLocal = cycle("cycle-local", updatedAt = 100, yearMonth = "2027-01")
        val cycleRemote = cycle("cycle-remote", updatedAt = 200, yearMonth = "2027-01")
        val local = SyncPayload(
            cycles = listOf(cycleLocal),
            allocations = listOf(
                allocation("alloc-local", cycleId = "cycle-local", envelopeId = "env-1", updatedAt = 100),
                allocation("alloc-local-b", cycleId = "cycle-local", envelopeId = "env-2", updatedAt = 100),
            ),
            expenses = listOf(expense("exp-local", updatedAt = 100).copy(monthCycleId = "cycle-local")),
        )
        val remote = SyncPayload(
            cycles = listOf(cycleRemote),
            allocations = listOf(
                allocation("alloc-remote", cycleId = "cycle-remote", envelopeId = "env-1", updatedAt = 250),
            ),
            expenses = listOf(expense("exp-remote", updatedAt = 200).copy(monthCycleId = "cycle-remote")),
        )

        val merged = SyncMerger.merge(local, remote)
        val reversed = SyncMerger.merge(remote, local)

        assertEquals(merged, reversed)
        // Newer cycle wins, so every child row now references its UUID.
        assertEquals(listOf("cycle-remote"), merged.cycles.map { it.id })
        assertTrue(merged.expenses.all { it.monthCycleId == "cycle-remote" })
        assertEquals(setOf("exp-local", "exp-remote"), merged.expenses.map { it.id }.toSet())
        assertTrue(merged.allocations.all { it.monthCycleId == "cycle-remote" })
        // The allocation for env-1 collapsed to the newer record; env-2's was kept.
        assertEquals(2, merged.allocations.size)
        assertEquals(
            "alloc-remote",
            merged.allocations.single { it.envelopeId == "env-1" }.id,
        )
        assertEquals(
            "alloc-local-b",
            merged.allocations.single { it.envelopeId == "env-2" }.id,
        )
    }

    @Test
    fun mergePinsCurrentSchemaVersion() {
        val merged = SyncMerger.merge(
            SyncPayload(schemaVersion = 0).copy(schemaVersion = 0),
            SyncPayload(schemaVersion = 1),
        )
        assertEquals(SyncPayload.SCHEMA_VERSION, merged.schemaVersion)
        assertEquals(SyncPayload.SCHEMA_VERSION, SyncMerger.merge(SyncPayload(schemaVersion = 0), null).schemaVersion)
    }
}
