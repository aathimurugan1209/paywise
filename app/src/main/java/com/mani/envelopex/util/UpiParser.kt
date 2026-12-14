package com.mani.envelopex.util

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * A parsed UPI payment request. [amountPaise] is null when the QR is open-ended.
 */
data class UpiPaymentRequest(
    val payeeAddress: String,
    val payeeName: String?,
    val amountPaise: Long?,
    val currency: String,
    val transactionNote: String?,
    val merchantCode: String?,
    val transactionRef: String?,
    val rawUri: String,
) {
    val hasFixedAmount: Boolean get() = amountPaise != null
}

enum class UpiParseError {
    NOT_UPI,
    MALFORMED,
    MISSING_PAYEE,
    INVALID_PAYEE,
    INVALID_AMOUNT,
    UNSUPPORTED_CURRENCY,
}

sealed interface UpiParseResult {
    data class Success(val request: UpiPaymentRequest) : UpiParseResult
    data class Failure(val reason: UpiParseError) : UpiParseResult
}

/**
 * Pure-Kotlin UPI URI parser. Deliberately does not use android.net.Uri so it can be
 * tested on the JVM and so query decoding is predictable across Android versions.
 */
object UpiParser {

    fun parse(raw: String?): UpiParseResult {
        val input = raw?.trim().orEmpty()
        if (input.isEmpty()) return UpiParseResult.Failure(UpiParseError.NOT_UPI)

        val schemeEnd = input.indexOf("://")
        if (schemeEnd <= 0) return UpiParseResult.Failure(UpiParseError.NOT_UPI)
        val scheme = input.substring(0, schemeEnd)
        if (!scheme.equals("upi", ignoreCase = true)) {
            return UpiParseResult.Failure(UpiParseError.NOT_UPI)
        }

        val remainder = input.substring(schemeEnd + 3)
        val withoutFragment = remainder.substringBefore('#')
        val host = withoutFragment.substringBefore('?').trimEnd('/')
        if (host.isNotEmpty() && !host.equals("pay", ignoreCase = true)) {
            return UpiParseResult.Failure(UpiParseError.MALFORMED)
        }

        val query = if ('?' in withoutFragment) withoutFragment.substringAfter('?') else ""
        val params = parseQuery(query)

        val payee = params["pa"]?.trim().orEmpty()
        if (payee.isEmpty()) return UpiParseResult.Failure(UpiParseError.MISSING_PAYEE)
        if (!isPlausibleUpiId(payee)) return UpiParseResult.Failure(UpiParseError.INVALID_PAYEE)

        val currency = params["cu"]?.trim()?.uppercase().orEmpty().ifEmpty { "INR" }
        if (currency != "INR") return UpiParseResult.Failure(UpiParseError.UNSUPPORTED_CURRENCY)

        val amountRaw = params["am"]?.trim()
        val amount = if (amountRaw.isNullOrEmpty()) {
            null
        } else {
            val parsed = Money.parseToPaise(amountRaw)
            if (parsed == null || parsed <= 0L) {
                return UpiParseResult.Failure(UpiParseError.INVALID_AMOUNT)
            }
            parsed
        }

        return UpiParseResult.Success(
            UpiPaymentRequest(
                payeeAddress = payee,
                payeeName = params["pn"]?.trim()?.takeIf { it.isNotEmpty() },
                amountPaise = amount,
                currency = currency,
                transactionNote = params["tn"]?.trim()?.takeIf { it.isNotEmpty() },
                merchantCode = params["mc"]?.trim()?.takeIf { it.isNotEmpty() },
                transactionRef = params["tr"]?.trim()?.takeIf { it.isNotEmpty() },
                rawUri = input,
            )
        )
    }

    /**
     * Builds a standard UPI deep link with all values percent-encoded. Some UPI apps
     * reject unknown/empty parameters, so only non-empty values are emitted.
     */
    fun buildPayUri(
        payeeAddress: String,
        payeeName: String?,
        amountPaise: Long,
        note: String?,
        merchantCode: String? = null,
        transactionRef: String? = null,
    ): String {
        val params = linkedMapOf(
            "pa" to payeeAddress,
            "pn" to payeeName,
            "am" to Money.toUpiAmount(amountPaise),
            "cu" to "INR",
            "tn" to note,
            "mc" to merchantCode,
            "tr" to transactionRef,
        )
        val query = params.entries
            .filter { !it.value.isNullOrBlank() }
            .joinToString("&") { (key, value) -> "$key=${encode(value.orEmpty())}" }
        return "upi://pay?$query"
    }

    fun isPlausibleUpiId(value: String): Boolean {
        if (value.length < 3 || value.length > 255) return false
        if (value.any { it.isWhitespace() }) return false
        val at = value.indexOf('@')
        if (at <= 0 || at == value.lastIndex) return false
        return value.count { it == '@' } == 1
    }

    private fun parseQuery(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = linkedMapOf<String, String>()
        query.split('&').forEach { pair ->
            if (pair.isBlank()) return@forEach
            val key = pair.substringBefore('=')
            val value = if ('=' in pair) pair.substringAfter('=') else ""
            val decodedKey = decode(key)
            val decodedValue = decode(value)
            if (decodedKey.isNotEmpty() && decodedKey !in result) {
                result[decodedKey] = decodedValue
            }
        }
        return result
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, StandardCharsets.UTF_8.name())
    } catch (_: IllegalArgumentException) {
        value
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")
}
