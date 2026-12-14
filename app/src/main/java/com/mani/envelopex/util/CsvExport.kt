package com.mani.envelopex.util

import com.mani.envelopex.domain.model.ExpenseStatus
import com.mani.envelopex.domain.model.MonthSnapshot

/** Pure CSV builder so report export can be unit tested. */
object CsvExport {

    fun escape(value: String?): String {
        val safe = value.orEmpty()
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + safe.replace("\"", "\"\"") + "\""
        } else {
            safe
        }
    }

    fun monthCsv(snapshot: MonthSnapshot): String {
        val builder = StringBuilder()
        builder.appendLine("EnvelopeX monthly report")
        builder.appendLine("Month,${escape(DateUtils.monthLabel(snapshot.cycle.yearMonth))}")
        builder.appendLine("Salary paise,${snapshot.cycle.salaryAmountPaise}")
        builder.appendLine("Allocated paise,${snapshot.totalAllocatedPaise}")
        builder.appendLine("Spent paise,${snapshot.totalSpentPaise}")
        builder.appendLine("Remaining paise,${snapshot.totalRemainingPaise}")
        builder.appendLine()
        builder.appendLine("Allocation summary")
        builder.appendLine("Envelope,Allocated,Spent,Transferred in,Transferred out,Balance")
        snapshot.envelopeBalances.forEach { balance ->
            builder.appendLine(
                listOf(
                    escape(balance.envelope.name),
                    balance.allocatedPaise.toString(),
                    balance.spentPaise.toString(),
                    balance.transferredInPaise.toString(),
                    balance.transferredOutPaise.toString(),
                    balance.balancePaise.toString(),
                ).joinToString(",")
            )
        }
        builder.appendLine()
        builder.appendLine("Expenses")
        builder.appendLine("Date,Payee,UPI ID,Envelope,Amount,Status,Source,Note")
        snapshot.expenses.sortedBy { it.timestamp }.forEach { expense ->
            builder.appendLine(
                listOf(
                    escape(DateUtils.dateLabel(expense.timestamp)),
                    escape(expense.payeeName),
                    escape(expense.payeeUpiId),
                    escape(snapshot.envelopeName(expense.envelopeId)),
                    expense.amountPaise.toString(),
                    escape(expense.status.name),
                    escape(expense.source.name),
                    escape(expense.note),
                ).joinToString(",")
            )
        }
        builder.appendLine()
        builder.appendLine("Transfers")
        builder.appendLine("Date,From,To,Amount,Note")
        snapshot.transfers.sortedBy { it.timestamp }.forEach { transfer ->
            builder.appendLine(
                listOf(
                    escape(DateUtils.dateLabel(transfer.timestamp)),
                    escape(snapshot.envelopeName(transfer.fromEnvelopeId)),
                    escape(snapshot.envelopeName(transfer.toEnvelopeId)),
                    transfer.amountPaise.toString(),
                    escape(transfer.note),
                ).joinToString(",")
            )
        }
        builder.appendLine()
        val confirmed = snapshot.expenses.count { it.status == ExpenseStatus.CONFIRMED }
        builder.appendLine("Confirmed expenses,${confirmed}")
        return builder.toString()
    }

    fun fileName(yearMonth: String): String = "envelopex-$yearMonth.csv"
}
