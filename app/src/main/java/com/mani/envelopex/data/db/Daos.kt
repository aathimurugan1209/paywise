package com.mani.envelopex.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local reads hide soft-deleted tombstones. The `*IncludingDeleted` queries are used by
 * the sync engine, whose last-write-wins merge must see deletions as records too.
 */
@Dao
interface EnvelopeDao {

    @Query("SELECT * FROM envelopes WHERE isActive = 1 AND isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE isDeleted = 0 ORDER BY isActive DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes WHERE isDeleted = 0 ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<EnvelopeEntity>

    @Query("SELECT * FROM envelopes ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllIncludingDeleted(): List<EnvelopeEntity>

    @Query("SELECT * FROM envelopes WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: String): EnvelopeEntity?

    @Query("SELECT * FROM envelopes WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): EnvelopeEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM envelopes WHERE isDeleted = 0")
    suspend fun maxSortOrder(): Int

    @Query("SELECT COUNT(*) FROM expenses WHERE envelopeId = :envelopeId AND isDeleted = 0")
    suspend fun expenseCount(envelopeId: String): Int

    @Query("SELECT COUNT(*) FROM transfers WHERE (fromEnvelopeId = :envelopeId OR toEnvelopeId = :envelopeId) AND isDeleted = 0")
    suspend fun transferCount(envelopeId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(envelope: EnvelopeEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(envelopes: List<EnvelopeEntity>)

    @Update
    suspend fun update(envelope: EnvelopeEntity)

    @Update
    suspend fun updateAll(envelopes: List<EnvelopeEntity>)

    @Upsert
    suspend fun upsertAll(envelopes: List<EnvelopeEntity>)

    @Upsert
    suspend fun upsert(envelope: EnvelopeEntity)

    @Query("DELETE FROM envelopes WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM envelopes")
    suspend fun clear()
}

@Dao
interface MonthCycleDao {

    @Query("SELECT * FROM month_cycles WHERE isDeleted = 0 ORDER BY yearMonth DESC LIMIT 1")
    fun observeLatest(): Flow<MonthCycleEntity?>

    @Query("SELECT * FROM month_cycles WHERE isDeleted = 0 ORDER BY yearMonth DESC")
    fun observeAll(): Flow<List<MonthCycleEntity>>

    @Query("SELECT * FROM month_cycles WHERE id = :id AND isDeleted = 0")
    fun observeById(id: String): Flow<MonthCycleEntity?>

    @Query("SELECT * FROM month_cycles WHERE isDeleted = 0 ORDER BY yearMonth DESC LIMIT 1")
    suspend fun getLatest(): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE yearMonth = :yearMonth AND isDeleted = 0 LIMIT 1")
    suspend fun getByYearMonth(yearMonth: String): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE yearMonth = :yearMonth ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getByYearMonthIncludingDeleted(yearMonth: String): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: String): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE isDeleted = 0 ORDER BY yearMonth ASC")
    suspend fun getAll(): List<MonthCycleEntity>

    @Query("SELECT * FROM month_cycles ORDER BY yearMonth ASC")
    suspend fun getAllIncludingDeleted(): List<MonthCycleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(cycle: MonthCycleEntity)

    @Upsert
    suspend fun upsertAll(cycles: List<MonthCycleEntity>)

    @Upsert
    suspend fun upsert(cycle: MonthCycleEntity)

    @Query("DELETE FROM month_cycles WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM month_cycles")
    suspend fun clear()
}

@Dao
interface AllocationDao {

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId AND isDeleted = 0")
    fun observeForCycle(cycleId: String): Flow<List<EnvelopeAllocationEntity>>

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId AND isDeleted = 0")
    suspend fun getForCycle(cycleId: String): List<EnvelopeAllocationEntity>

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId")
    suspend fun getForCycleIncludingDeleted(cycleId: String): List<EnvelopeAllocationEntity>

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId ORDER BY updatedAt DESC LIMIT 1")
    suspend fun getByCycleAndEnvelopeIncludingDeleted(
        cycleId: String,
        envelopeId: String,
    ): EnvelopeAllocationEntity?

    @Query("SELECT * FROM envelope_allocations WHERE isDeleted = 0 ORDER BY id ASC")
    suspend fun getAll(): List<EnvelopeAllocationEntity>

    @Query("SELECT * FROM envelope_allocations ORDER BY id ASC")
    suspend fun getAllIncludingDeleted(): List<EnvelopeAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(allocations: List<EnvelopeAllocationEntity>)

    @Upsert
    suspend fun upsertAll(allocations: List<EnvelopeAllocationEntity>)

    @Query("UPDATE envelope_allocations SET allocatedAmount = :amount, updatedAt = :updatedAt, isDeleted = 0 WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId")
    suspend fun updateAmount(cycleId: String, envelopeId: String, amount: Long, updatedAt: Long): Int

    @Query("DELETE FROM envelope_allocations WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId")
    suspend fun delete(cycleId: String, envelopeId: String)

    @Query("DELETE FROM envelope_allocations")
    suspend fun clear()
}

@Dao
interface ExpenseDao {

    @Query("SELECT * FROM expenses WHERE monthCycleId = :cycleId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun observeForCycle(cycleId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE status = 'PENDING' AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun observePending(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE monthCycleId = :cycleId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    suspend fun getForCycle(cycleId: String): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses ORDER BY timestamp ASC, id ASC")
    suspend fun getAllIncludingDeleted(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: String): ExpenseEntity?

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): ExpenseEntity?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId AND status = 'CONFIRMED' AND isDeleted = 0")
    suspend fun confirmedTotal(cycleId: String, envelopeId: String): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(expenses: List<ExpenseEntity>)

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Upsert
    suspend fun upsertAll(expenses: List<ExpenseEntity>)

    @Upsert
    suspend fun upsert(expense: ExpenseEntity)

    @Query("UPDATE expenses SET status = :status, upiTxnId = :txnId, responseCode = :responseCode, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, txnId: String?, responseCode: String?, updatedAt: Long)

    @Query("UPDATE expenses SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM expenses")
    suspend fun clear()
}

@Dao
interface TransferDao {

    @Query("SELECT * FROM transfers WHERE monthCycleId = :cycleId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun observeForCycle(cycleId: String): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE monthCycleId = :cycleId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    suspend fun getForCycle(cycleId: String): List<TransferEntity>

    @Query("SELECT * FROM transfers WHERE isDeleted = 0 ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<TransferEntity>

    @Query("SELECT * FROM transfers ORDER BY timestamp ASC, id ASC")
    suspend fun getAllIncludingDeleted(): List<TransferEntity>

    @Query("SELECT * FROM transfers WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: String): TransferEntity?

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getByIdIncludingDeleted(id: String): TransferEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transfer: TransferEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(transfers: List<TransferEntity>)

    @Upsert
    suspend fun upsertAll(transfers: List<TransferEntity>)

    @Upsert
    suspend fun upsert(transfer: TransferEntity)

    @Query("UPDATE transfers SET isDeleted = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun hardDelete(id: String)

    @Query("DELETE FROM transfers")
    suspend fun clear()
}
