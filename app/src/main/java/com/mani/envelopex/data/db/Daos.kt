package com.mani.envelopex.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface EnvelopeDao {

    @Query("SELECT * FROM envelopes WHERE isActive = 1 ORDER BY sortOrder ASC, id ASC")
    fun observeActive(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes ORDER BY isActive DESC, sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<EnvelopeEntity>>

    @Query("SELECT * FROM envelopes ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<EnvelopeEntity>

    @Query("SELECT * FROM envelopes WHERE id = :id")
    suspend fun getById(id: Long): EnvelopeEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM envelopes")
    suspend fun maxSortOrder(): Int

    @Query("SELECT COUNT(*) FROM expenses WHERE envelopeId = :envelopeId")
    suspend fun expenseCount(envelopeId: Long): Int

    @Query("SELECT COUNT(*) FROM transfers WHERE fromEnvelopeId = :envelopeId OR toEnvelopeId = :envelopeId")
    suspend fun transferCount(envelopeId: Long): Int

    @Insert
    suspend fun insert(envelope: EnvelopeEntity): Long

    @Insert
    suspend fun insertAll(envelopes: List<EnvelopeEntity>): List<Long>

    @Update
    suspend fun update(envelope: EnvelopeEntity)

    @Update
    suspend fun updateAll(envelopes: List<EnvelopeEntity>)

    @Query("DELETE FROM envelopes WHERE id = :id")
    suspend fun hardDelete(id: Long)

    @Query("DELETE FROM envelopes")
    suspend fun clear()
}

@Dao
interface MonthCycleDao {

    @Query("SELECT * FROM month_cycles ORDER BY yearMonth DESC LIMIT 1")
    fun observeLatest(): Flow<MonthCycleEntity?>

    @Query("SELECT * FROM month_cycles ORDER BY yearMonth DESC")
    fun observeAll(): Flow<List<MonthCycleEntity>>

    @Query("SELECT * FROM month_cycles WHERE id = :id")
    fun observeById(id: Long): Flow<MonthCycleEntity?>

    @Query("SELECT * FROM month_cycles ORDER BY yearMonth DESC LIMIT 1")
    suspend fun getLatest(): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE yearMonth = :yearMonth LIMIT 1")
    suspend fun getByYearMonth(yearMonth: String): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles WHERE id = :id")
    suspend fun getById(id: Long): MonthCycleEntity?

    @Query("SELECT * FROM month_cycles ORDER BY yearMonth ASC")
    suspend fun getAll(): List<MonthCycleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(cycle: MonthCycleEntity): Long

    @Query("DELETE FROM month_cycles")
    suspend fun clear()
}

@Dao
interface AllocationDao {

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId")
    fun observeForCycle(cycleId: Long): Flow<List<EnvelopeAllocationEntity>>

    @Query("SELECT * FROM envelope_allocations WHERE monthCycleId = :cycleId")
    suspend fun getForCycle(cycleId: Long): List<EnvelopeAllocationEntity>

    @Query("SELECT * FROM envelope_allocations ORDER BY id ASC")
    suspend fun getAll(): List<EnvelopeAllocationEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(allocations: List<EnvelopeAllocationEntity>)

    @Query("UPDATE envelope_allocations SET allocatedAmount = :amount WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId")
    suspend fun updateAmount(cycleId: Long, envelopeId: Long, amount: Long): Int

    @Query("DELETE FROM envelope_allocations WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId")
    suspend fun delete(cycleId: Long, envelopeId: Long)

    @Query("DELETE FROM envelope_allocations")
    suspend fun clear()
}

@Dao
interface ExpenseDao {

    @Query("SELECT * FROM expenses WHERE monthCycleId = :cycleId ORDER BY timestamp DESC, id DESC")
    fun observeForCycle(cycleId: Long): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE status = 'PENDING' ORDER BY timestamp DESC, id DESC")
    fun observePending(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY timestamp DESC, id DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE monthCycleId = :cycleId ORDER BY timestamp DESC, id DESC")
    suspend fun getForCycle(cycleId: Long): List<ExpenseEntity>

    @Query("SELECT * FROM expenses ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    @Query("SELECT COALESCE(SUM(amount), 0) FROM expenses WHERE monthCycleId = :cycleId AND envelopeId = :envelopeId AND status = 'CONFIRMED'")
    suspend fun confirmedTotal(cycleId: Long, envelopeId: Long): Long

    @Insert
    suspend fun insert(expense: ExpenseEntity): Long

    @Insert
    suspend fun insertAll(expenses: List<ExpenseEntity>)

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Query("UPDATE expenses SET status = :status, upiTxnId = :txnId, responseCode = :responseCode WHERE id = :id")
    suspend fun updateStatus(id: Long, status: String, txnId: String?, responseCode: String?)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun clear()
}

@Dao
interface TransferDao {

    @Query("SELECT * FROM transfers WHERE monthCycleId = :cycleId ORDER BY timestamp DESC, id DESC")
    fun observeForCycle(cycleId: Long): Flow<List<TransferEntity>>

    @Query("SELECT * FROM transfers WHERE monthCycleId = :cycleId ORDER BY timestamp DESC, id DESC")
    suspend fun getForCycle(cycleId: Long): List<TransferEntity>

    @Query("SELECT * FROM transfers ORDER BY timestamp ASC, id ASC")
    suspend fun getAll(): List<TransferEntity>

    @Query("SELECT * FROM transfers WHERE id = :id")
    suspend fun getById(id: Long): TransferEntity?

    @Insert
    suspend fun insert(transfer: TransferEntity): Long

    @Insert
    suspend fun insertAll(transfers: List<TransferEntity>)

    @Query("DELETE FROM transfers WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM transfers")
    suspend fun clear()
}
