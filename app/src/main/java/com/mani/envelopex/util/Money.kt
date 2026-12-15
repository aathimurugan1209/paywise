package com.mani.envelopex.util

import kotlin.math.abs

/**
 * All money in EnvelopeX is stored as a [Long] number of paise. This object is the
 * single source of truth for parsing and formatting. It is pure Kotlin so it can be
 * unit tested on the JVM and used from any layer.
 */
object Money {

    const val MAX_PAISE: Long = 9_999_999_999_999L // ~₹999 crore, plenty for a salary app
    const val SYMBOL = "₹"

    private val amountPattern = Regex("^[+-]?\\d{1,12}(\\.\\d{1,2})?$")

    /** Formats paise as Indian-grouped rupees, e.g. 12500000 -> "₹1,25,000". */
    fun format(paise: Long, includeDecimalsWhenPresent: Boolean = true): String {
        val sign = if (paise < 0) "-" else ""
        val absolute = abs(paise)
        val rupees = absolute / 100
        val fraction = (absolute % 100).toInt()
        val grouped = groupIndian(rupees.toString())
        return if (includeDecimalsWhenPresent && fraction != 0) {
            "$sign$SYMBOL$grouped.${fraction.toString().padStart(2, '0')}"
        } else {
            "$sign$SYMBOL$grouped"
        }
    }

    /** Always shows two decimal places: "₹1,25,000.00". */
    fun formatWithPaise(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val absolute = abs(paise)
        val rupees = absolute / 100
        val fraction = (absolute % 100).toInt()
        return "$sign$SYMBOL${groupIndian(rupees.toString())}.${fraction.toString().padStart(2, '0')}"
    }

    /** Formats the absolute value (used in labels where the sign is shown separately). */
    fun formatUnsigned(paise: Long): String = format(abs(paise))

    /**
     * Compact display for chart axes: ₹950, ₹12.5k, ₹1.2L, ₹1.1Cr.
     */
    fun formatCompact(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val rupees = abs(paise) / 100
        return when {
            rupees >= 10_000_000 -> "$sign$SYMBOL${oneDecimal(rupees / 10_000_000.0)}Cr"
            rupees >= 100_000 -> "$sign$SYMBOL${oneDecimal(rupees / 100_000.0)}L"
            rupees >= 1_000 -> "$sign$SYMBOL${oneDecimal(rupees / 1_000.0)}k"
            else -> "$sign$SYMBOL$rupees"
        }
    }

    private fun oneDecimal(value: Double): String {
        val rounded = (value * 10).toLong() / 10.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
    }

    /**
     * Parses user input or a UPI `am` value into paise. Accepts "1,25,000", "₹1250",
     * "1250.5", "1250.50", optional leading sign. Returns null for malformed input,
     * more than two decimal places, or values beyond [MAX_PAISE].
     */
    fun parseToPaise(input: String?): Long? {
        if (input == null) return null
        var cleaned = input.trim()
            .replace(SYMBOL, "")
            .replace("INR", "", ignoreCase = true)
            .replace(",", "")
            .replace(" ", "")
            .replace("\u00A0", "")
        if (cleaned.isEmpty()) return null
        if (!amountPattern.matches(cleaned)) return null
        val negative = cleaned.startsWith("-")
        cleaned = cleaned.removePrefix("+").removePrefix("-")
        val parts = cleaned.split('.')
        val rupees = parts[0].toLongOrNull() ?: return null
        val fraction = if (parts.size > 1) {
            parts[1].padEnd(2, '0').toLongOrNull() ?: return null
        } else {
            0L
        }
        if (rupees > MAX_PAISE / 100) return null
        val paise = rupees * 100 + fraction
        if (paise > MAX_PAISE) return null
        return if (negative) -paise else paise
    }

    /** Plain decimal without grouping, for text fields: 12500050 -> "125000.50". */
    fun toPlainDecimal(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val absolute = abs(paise)
        val fraction = (absolute % 100).toInt()
        return if (fraction == 0) {
            "$sign${absolute / 100}"
        } else {
            "$sign${absolute / 100}.${fraction.toString().padStart(2, '0')}"
        }
    }

    /** Amount with exactly two decimals for the UPI `am` parameter. */
    fun toUpiAmount(paise: Long): String = toPlainDecimal(paise)

    /**
     * Filters a raw text-field value to digits and at most one decimal separator with
     * two decimals. Keeps the caret logic in the UI simple.
     */
    fun sanitizeInput(raw: String, maxRupeeDigits: Int = 9): String {
        val filtered = raw.filter { it.isDigit() || it == '.' }
        if (filtered.isEmpty()) return ""
        val firstDot = filtered.indexOf('.')
        val intPart: String
        val decimalPart: String
        if (firstDot >= 0) {
            intPart = filtered.substring(0, firstDot).take(maxRupeeDigits)
            decimalPart = filtered.substring(firstDot + 1).filter { it.isDigit() }.take(2)
        } else {
            intPart = filtered.take(maxRupeeDigits)
            decimalPart = ""
        }
        return if (firstDot >= 0) "$intPart.$decimalPart" else intPart
    }

    fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val builder = StringBuilder()
        rest.forEachIndexed { index, char ->
            builder.append(char)
            val remaining = rest.length - index - 1
            if (remaining > 0 && remaining % 2 == 0) builder.append(',')
        }
        return "$builder,$lastThree"
    }

    /** Rounds paise to the nearest whole rupee (half-up), returning paise in multiples of 100. */
    fun roundToRupee(paise: Long): Long {
        val sign = if (paise < 0L) -1L else 1L
        return sign * ((abs(paise) + 50L) / 100L) * 100L
    }

    /** Percentage of [part] in [total], rounded to a whole number, clamped 0..999. */
    fun percent(part: Long, total: Long): Int {
        if (total <= 0L) return 0
        return ((part.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 999)
    }
}
