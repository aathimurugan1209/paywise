package com.mani.envelopex.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.util.newUuid
import kotlinx.serialization.Serializable

/**
 * Every synced table has a UUID string primary key, [updatedAt] (epoch millis) and
 * [isDeleted] (soft-delete tombstone). Balances are never stored; they are always
 * computed from allocations, expenses and transfers.
 */
@Serializable
@Entity(
    tableName = "envelopes",
    indices = [Index("isActive"), Index("sortOrder"), Index("updatedAt")],
)
data class EnvelopeEntity(
    @PrimaryKey val id: String = newUuid(),
    val name: String,
    val icon: String,
    val colorHex: String,
    val monthlyLimit: Long,
    val sortOrder: Int,
    val isActive: Boolean = true,
    @ColumnInfo(defaultValue = "1")
    val countsTowardDailySpend: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "month_cycles",
    indices = [Index("yearMonth"), Index("updatedAt")],
)
data class MonthCycleEntity(
    @PrimaryKey val id: String = newUuid(),
    val yearMonth: String,
    val salaryAmount: Long,
    val creditDate: Int,
    val startedAt: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "envelope_allocations",
    foreignKeys = [
        ForeignKey(
            entity = MonthCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["monthCycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelopeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("monthCycleId"),
        Index("envelopeId"),
        Index(value = ["monthCycleId", "envelopeId"]),
        Index("updatedAt"),
    ],
)
data class EnvelopeAllocationEntity(
    @PrimaryKey val id: String = newUuid(),
    val monthCycleId: String,
    val envelopeId: String,
    val allocatedAmount: Long,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["envelopeId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = MonthCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["monthCycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("envelopeId"),
        Index("monthCycleId"),
        Index("status"),
        Index("timestamp"),
        Index("updatedAt"),
    ],
)
data class ExpenseEntity(
    @PrimaryKey val id: String = newUuid(),
    val envelopeId: String,
    val monthCycleId: String,
    val amount: Long,
    val payeeName: String,
    val payeeUpiId: String?,
    val note: String?,
    val timestamp: Long,
    val status: ExpenseStatus,
    val source: ExpenseSource,
    val upiTxnId: String? = null,
    val responseCode: String? = null,
    val createdAt: Long = timestamp,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)

@Serializable
@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromEnvelopeId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = EnvelopeEntity::class,
            parentColumns = ["id"],
            childColumns = ["toEnvelopeId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = MonthCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["monthCycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("fromEnvelopeId"),
        Index("toEnvelopeId"),
        Index("monthCycleId"),
        Index("timestamp"),
        Index("updatedAt"),
    ],
)
data class TransferEntity(
    @PrimaryKey val id: String = newUuid(),
    val fromEnvelopeId: String,
    val toEnvelopeId: String,
    val monthCycleId: String,
    val amount: Long,
    val timestamp: Long,
    val note: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
)
