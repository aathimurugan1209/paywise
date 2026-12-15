package com.mani.envelopex.data.sync

import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity

/**
 * Pure last-write-wins merge by UUID, including tombstones (isDeleted). Records present
 * on only one side are always kept, so two devices that independently created data never
 * discard each other's work.
 *
 * Conflict rules per record:
 *  - higher updatedAt wins;
 *  - on an equal timestamp a soft-deleted record wins over a live one, so a delete is
 *    never accidentally resurrected by a simultaneous edit;
 *  - otherwise the lexicographically larger record.toString() wins, which is symmetric
 *    and makes both devices converge on the same value.
 *
 * Two natural keys also exist in the ledger schema: a salary month (yearMonth) is unique
 * among cycles, and an allocation is unique per (monthCycleId, envelopeId). Two offline
 * devices can create different UUIDs for the same natural key, so the merge picks one
 * winner and remaps child rows to it, which keeps the DB constraints valid and totals
 * correct on every device.
 */
object SyncMerger {

    fun merge(local: SyncPayload, remote: SyncPayload?): SyncPayload {
        val remoteEnvelopes = remote?.envelopes ?: emptyList()
        val remoteCycles = remote?.cycles ?: emptyList()
        val remoteAllocations = remote?.allocations ?: emptyList()
        val remoteExpenses = remote?.expenses ?: emptyList()
        val remoteTransfers = remote?.transfers ?: emptyList()

        val rawCycles = mergeRecords(
            local = local.cycles,
            remote = remoteCycles,
            idOf = MonthCycleEntity::id,
            updatedAtOf = MonthCycleEntity::updatedAt,
            deletedOf = MonthCycleEntity::isDeleted,
        )
        val (cycles, cycleIdRemap) = dedupeCycles(rawCycles)

        val rawAllocations = mergeRecords(
            local = local.allocations,
            remote = remoteAllocations,
            idOf = EnvelopeAllocationEntity::id,
            updatedAtOf = EnvelopeAllocationEntity::updatedAt,
            deletedOf = EnvelopeAllocationEntity::isDeleted,
        ).map { it.copy(monthCycleId = cycleIdRemap[it.monthCycleId] ?: it.monthCycleId) }

        val expenses = mergeRecords(
            local = local.expenses,
            remote = remoteExpenses,
            idOf = ExpenseEntity::id,
            updatedAtOf = ExpenseEntity::updatedAt,
            deletedOf = ExpenseEntity::isDeleted,
        ).map { it.copy(monthCycleId = cycleIdRemap[it.monthCycleId] ?: it.monthCycleId) }

        val transfers = mergeRecords(
            local = local.transfers,
            remote = remoteTransfers,
            idOf = TransferEntity::id,
            updatedAtOf = TransferEntity::updatedAt,
            deletedOf = TransferEntity::isDeleted,
        ).map { it.copy(monthCycleId = cycleIdRemap[it.monthCycleId] ?: it.monthCycleId) }

        return SyncPayload(
            schemaVersion = SyncPayload.SCHEMA_VERSION,
            generatedAt = if (remote == null) {
                local.generatedAt
            } else {
                maxOf(local.generatedAt, remote.generatedAt)
            },
            envelopes = mergeRecords(
                local = local.envelopes,
                remote = remoteEnvelopes,
                idOf = EnvelopeEntity::id,
                updatedAtOf = EnvelopeEntity::updatedAt,
                deletedOf = EnvelopeEntity::isDeleted,
            ),
            cycles = cycles,
            allocations = dedupeAllocations(rawAllocations),
            expenses = expenses,
            transfers = transfers,
            settings = if (remote == null) local.settings else mergeSettings(local.settings, remote.settings),
        )
    }

    /**
     * A salary month is unique by yearMonth. Keep the last-written cycle for each month
     * (tombstones participate so a deletion can win) and return a remap from every losing
     * cycle id to the winning id so allocations, expenses and transfers follow it.
     */
    private fun dedupeCycles(
        records: List<MonthCycleEntity>,
    ): Pair<List<MonthCycleEntity>, Map<String, String>> {
        val byMonth = linkedMapOf<String, MonthCycleEntity>()
        records.forEach { record ->
            val existing = byMonth[record.yearMonth]
            byMonth[record.yearMonth] = if (existing == null) {
                record
            } else {
                pick(
                    existing,
                    record,
                    MonthCycleEntity::updatedAt,
                    MonthCycleEntity::isDeleted,
                )
            }
        }
        val winners = byMonth.values.sortedBy { it.id }
        val winnerByMonth = winners.associateBy { it.yearMonth }
        val remap = records.associate { record ->
            record.id to winnerByMonth.getValue(record.yearMonth).id
        }
        return winners to remap
    }

    /**
     * An allocation is semantically unique per (monthCycleId, envelopeId). Two offline
     * devices can each create one with different UUIDs for the same pair; keep only the
     * last-written record so totals never double-count. A soft-deleted allocation still
     * participates and can win the pair with its tombstone.
     */
    private fun dedupeAllocations(
        records: List<EnvelopeAllocationEntity>,
    ): List<EnvelopeAllocationEntity> {
        val byNaturalKey = linkedMapOf<Pair<String, String>, EnvelopeAllocationEntity>()
        records.forEach { record ->
            val key = record.monthCycleId to record.envelopeId
            val existing = byNaturalKey[key]
            byNaturalKey[key] = if (existing == null) {
                record
            } else {
                pick(
                    existing,
                    record,
                    EnvelopeAllocationEntity::updatedAt,
                    EnvelopeAllocationEntity::isDeleted,
                )
            }
        }
        return byNaturalKey.values.sortedBy { it.id }
    }

    private fun mergeSettings(local: SyncedSettings?, remote: SyncedSettings?): SyncedSettings? = when {
        local == null -> remote
        remote == null -> local
        local.updatedAt > remote.updatedAt -> local
        remote.updatedAt > local.updatedAt -> remote
        else -> if (local.toString() >= remote.toString()) local else remote
    }

    private fun <T> mergeRecords(
        local: List<T>,
        remote: List<T>,
        idOf: (T) -> String,
        updatedAtOf: (T) -> Long,
        deletedOf: (T) -> Boolean,
    ): List<T> {
        val merged = linkedMapOf<String, T>()
        local.forEach { merged[idOf(it)] = it }
        remote.forEach { remoteRecord ->
            val id = idOf(remoteRecord)
            val localRecord = merged[id]
            merged[id] = if (localRecord == null) {
                remoteRecord
            } else {
                pick(localRecord, remoteRecord, updatedAtOf, deletedOf)
            }
        }
        return merged.values.sortedBy(idOf)
    }

    fun <T> pick(
        local: T,
        remote: T,
        updatedAtOf: (T) -> Long,
        deletedOf: (T) -> Boolean,
    ): T {
        val localUpdated = updatedAtOf(local)
        val remoteUpdated = updatedAtOf(remote)
        return when {
            localUpdated > remoteUpdated -> local
            remoteUpdated > localUpdated -> remote
            deletedOf(local) && !deletedOf(remote) -> local
            deletedOf(remote) && !deletedOf(local) -> remote
            else -> if (local.toString() >= remote.toString()) local else remote
        }
    }
}
