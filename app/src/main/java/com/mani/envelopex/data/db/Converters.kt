package com.mani.envelopex.data.db

import androidx.room.TypeConverter
import com.mani.envelopex.domain.model.ExpenseSource
import com.mani.envelopex.domain.model.ExpenseStatus

class Converters {

    @TypeConverter
    fun expenseStatusToString(value: ExpenseStatus): String = value.name

    @TypeConverter
    fun stringToExpenseStatus(value: String): ExpenseStatus =
        runCatching { ExpenseStatus.valueOf(value) }.getOrDefault(ExpenseStatus.PENDING)

    @TypeConverter
    fun expenseSourceToString(value: ExpenseSource): String = value.name

    @TypeConverter
    fun stringToExpenseSource(value: String): ExpenseSource =
        runCatching { ExpenseSource.valueOf(value) }.getOrDefault(ExpenseSource.MANUAL)
}
