package com.mani.envelopex.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "envelopes",
    indices = [Index("isActive"), Index("sortOrder")],
)
data class EnvelopeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val icon: String,
    val colorHex: String,
    val monthlyLimit: Long,
    val sortOrder: Int,
    val isActive: Boolean = true,
    @ColumnInfo(defaultValue = "1")
    val countsTowardDailySpend: Boolean = true,
)

@Serializable
@Entity(
    tableName = "month_cycles",
    indices = [Index(value = ["yearMonth"], unique = true)],
)
data class MonthCycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val yearMonth: String,
    val salaryAmount: Long,
    val creditDate: Int,
    val startedAt: Long,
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
        Index(value = ["monthCycleId", "envelopeId"], unique = true),
    ],
)
data class EnvelopeAllocationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val monthCycleId: Long,
    val envelopeId: Long,
    val allocatedAmount: Long,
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
    ],
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val envelopeId: Long,
    val monthCycleId: Long,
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
    ],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fromEnvelopeId: Long,
    val toEnvelopeId: Long,
    val monthCycleId: Long,
    val amount: Long,
    val timestamp: Long,
    val note: String? = null,
)
