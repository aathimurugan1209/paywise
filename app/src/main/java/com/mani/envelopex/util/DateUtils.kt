package com.mani.envelopex.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Date helpers. java.time is available on API 24+ through core library desugaring.
 * All year-month keys use the ISO "2026-12" form stored in Room.
 */
object DateUtils {

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun today(): LocalDate = LocalDate.now(zone())

    fun yearMonthKey(date: LocalDate = today()): String =
        "%04d-%02d".format(Locale.US, date.year, date.monthValue)

    fun yearMonthKey(timestamp: Long): String =
        yearMonthKey(Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate())

    fun parseYearMonth(key: String): YearMonth? = try {
        YearMonth.parse(key)
    } catch (_: Exception) {
        null
    }

    fun monthLabel(key: String): String {
        val ym = parseYearMonth(key) ?: return key
        val month = ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
        return "$month ${ym.year}"
    }

    fun monthShortLabel(key: String): String {
        val ym = parseYearMonth(key) ?: return key
        val month = ym.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
        return "$month ${ym.year}"
    }

    fun monthName(key: String): String {
        val ym = parseYearMonth(key) ?: return key
        return ym.month.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }

    fun dateLabel(timestamp: Long): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()
        return date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))
    }

    fun shortDateLabel(timestamp: Long): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()
        return date.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
    }

    fun dayOfWeek(timestamp: Long): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()
        return date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }

    fun timeLabel(timestamp: Long): String {
        val time = Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalTime()
        return time.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))
    }

    fun isToday(timestamp: Long): Boolean =
        Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate() == today()

    fun isYesterday(timestamp: Long): Boolean =
        Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate() == today().minusDays(1)

    fun daysInMonth(key: String): Int = parseYearMonth(key)?.lengthOfMonth() ?: 30

    fun daysLeftInMonth(key: String, reference: LocalDate = today()): Int {
        val ym = parseYearMonth(key) ?: return 0
        if (YearMonth.from(reference) == ym) {
            return (ym.lengthOfMonth() - reference.dayOfMonth + 1).coerceAtLeast(0)
        }
        return if (YearMonth.from(reference) < ym) ym.lengthOfMonth() else 0
    }

    fun startOfMonthMillis(key: String): Long {
        val ym = parseYearMonth(key) ?: YearMonth.now(zone())
        return ym.atDay(1).atStartOfDay(zone()).toInstant().toEpochMilli()
    }

    fun endOfMonthMillis(key: String): Long {
        val ym = parseYearMonth(key) ?: YearMonth.now(zone())
        return ym.atEndOfMonth().atTime(23, 59, 59).atZone(zone()).toInstant().toEpochMilli()
    }

    fun startOfDayMillis(timestamp: Long): Long =
        Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()
            .atStartOfDay(zone()).toInstant().toEpochMilli()

    fun endOfDayMillis(timestamp: Long): Long =
        Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()
            .atTime(23, 59, 59, 999_000_000).atZone(zone()).toInstant().toEpochMilli()

    fun dateToMillis(date: LocalDate): Long =
        date.atStartOfDay(zone()).toInstant().toEpochMilli()

    fun millisToLocalDate(timestamp: Long): LocalDate =
        Instant.ofEpochMilli(timestamp).atZone(zone()).toLocalDate()

    fun nextMonthKey(key: String): String {
        val ym = parseYearMonth(key) ?: YearMonth.now(zone())
        return yearMonthKey(ym.plusMonths(1).atDay(1))
    }

    fun previousMonthKey(key: String): String {
        val ym = parseYearMonth(key) ?: YearMonth.now(zone())
        return yearMonthKey(ym.minusMonths(1).atDay(1))
    }

    /** The cycle month to use when salary is credited on [creditDay]. */
    fun cycleMonthForCredit(creditDay: Int, reference: LocalDate = today()): String {
        val safeDay = creditDay.coerceIn(1, 31)
        return if (reference.dayOfMonth >= safeDay) {
            yearMonthKey(reference)
        } else {
            yearMonthKey(YearMonth.from(reference).minusMonths(1).atDay(1))
        }
    }

    fun timestampAt(yearMonth: String, dayOfMonth: Int, hour: Int = 12): Long {
        val ym = parseYearMonth(yearMonth) ?: YearMonth.now(zone())
        val day = dayOfMonth.coerceIn(1, ym.lengthOfMonth())
        return LocalDateTime.of(ym.year, ym.monthValue, day, hour, 0)
            .atZone(zone()).toInstant().toEpochMilli()
    }

    fun nowMillis(): Long = System.currentTimeMillis()
}
