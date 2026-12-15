package com.mani.envelopex.data

import com.mani.envelopex.data.db.EnvelopeAllocationEntity
import com.mani.envelopex.data.db.EnvelopeEntity
import com.mani.envelopex.data.db.ExpenseEntity
import com.mani.envelopex.data.db.MonthCycleEntity
import com.mani.envelopex.data.db.TransferEntity
import com.mani.envelopex.domain.model.Envelope
import com.mani.envelopex.domain.model.EnvelopeAllocation
import com.mani.envelopex.domain.model.Expense
import com.mani.envelopex.domain.model.MonthCycle
import com.mani.envelopex.domain.model.Transfer

fun EnvelopeEntity.toDomain(): Envelope = Envelope(
    id = id,
    name = name,
    icon = icon,
    colorHex = colorHex,
    monthlyLimitPaise = monthlyLimit,
    sortOrder = sortOrder,
    isActive = isActive,
    countsTowardDailySpend = countsTowardDailySpend,
)

fun MonthCycleEntity.toDomain(): MonthCycle = MonthCycle(
    id = id,
    yearMonth = yearMonth,
    salaryAmountPaise = salaryAmount,
    creditDate = creditDate,
    startedAt = startedAt,
)

fun EnvelopeAllocationEntity.toDomain(): EnvelopeAllocation = EnvelopeAllocation(
    id = id,
    monthCycleId = monthCycleId,
    envelopeId = envelopeId,
    allocatedAmountPaise = allocatedAmount,
)

fun ExpenseEntity.toDomain(): Expense = Expense(
    id = id,
    envelopeId = envelopeId,
    monthCycleId = monthCycleId,
    amountPaise = amount,
    payeeName = payeeName,
    payeeUpiId = payeeUpiId,
    note = note,
    timestamp = timestamp,
    status = status,
    source = source,
    upiTxnId = upiTxnId,
    responseCode = responseCode,
    createdAt = createdAt,
)

fun TransferEntity.toDomain(): Transfer = Transfer(
    id = id,
    fromEnvelopeId = fromEnvelopeId,
    toEnvelopeId = toEnvelopeId,
    monthCycleId = monthCycleId,
    amountPaise = amount,
    timestamp = timestamp,
    note = note,
)

fun Envelope.toEntity(): EnvelopeEntity = EnvelopeEntity(
    id = id,
    name = name,
    icon = icon,
    colorHex = colorHex,
    monthlyLimit = monthlyLimitPaise,
    sortOrder = sortOrder,
    isActive = isActive,
    countsTowardDailySpend = countsTowardDailySpend,
)

fun MonthCycle.toEntity(): MonthCycleEntity = MonthCycleEntity(
    id = id,
    yearMonth = yearMonth,
    salaryAmount = salaryAmountPaise,
    creditDate = creditDate,
    startedAt = startedAt,
)

fun EnvelopeAllocation.toEntity(): EnvelopeAllocationEntity = EnvelopeAllocationEntity(
    id = id,
    monthCycleId = monthCycleId,
    envelopeId = envelopeId,
    allocatedAmount = allocatedAmountPaise,
)

fun Expense.toEntity(): ExpenseEntity = ExpenseEntity(
    id = id,
    envelopeId = envelopeId,
    monthCycleId = monthCycleId,
    amount = amountPaise,
    payeeName = payeeName,
    payeeUpiId = payeeUpiId,
    note = note,
    timestamp = timestamp,
    status = status,
    source = source,
    upiTxnId = upiTxnId,
    responseCode = responseCode,
    createdAt = createdAt,
)

fun Transfer.toEntity(): TransferEntity = TransferEntity(
    id = id,
    fromEnvelopeId = fromEnvelopeId,
    toEnvelopeId = toEnvelopeId,
    monthCycleId = monthCycleId,
    amount = amountPaise,
    timestamp = timestamp,
    note = note,
)
