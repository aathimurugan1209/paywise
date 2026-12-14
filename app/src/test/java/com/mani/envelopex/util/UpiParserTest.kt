package com.mani.envelopex.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpiParserTest {

    @Test
    fun parsesStandardPaymentUri() {
        val result = UpiParser.parse(
            "upi://pay?pa=merchant@okaxis&pn=Coffee%20House&am=125.50&cu=INR&tn=Filter%20coffee"
        )
        assertTrue(result is UpiParseResult.Success)
        val request = (result as UpiParseResult.Success).request
        assertEquals("merchant@okaxis", request.payeeAddress)
        assertEquals("Coffee House", request.payeeName)
        assertEquals(12_550L, request.amountPaise)
        assertEquals("INR", request.currency)
        assertEquals("Filter coffee", request.transactionNote)
    }

    @Test
    fun acceptsOpenEndedQrWithoutAmount() {
        val result = UpiParser.parse("upi://pay?pa=someone@upi&pn=Someone")
        assertTrue(result is UpiParseResult.Success)
        val request = (result as UpiParseResult.Success).request
        assertNull(request.amountPaise)
        assertFalse(request.hasFixedAmount)
    }

    @Test
    fun rejectsNonUpiLinks() {
        assertEquals(
            UpiParseResult.Failure(UpiParseError.NOT_UPI),
            UpiParser.parse("https://example.com/pay?pa=a@b")
        )
        assertEquals(
            UpiParseResult.Failure(UpiParseError.NOT_UPI),
            UpiParser.parse("")
        )
        assertEquals(
            UpiParseResult.Failure(UpiParseError.NOT_UPI),
            UpiParser.parse(null)
        )
    }

    @Test
    fun rejectsMissingOrInvalidPayee() {
        assertEquals(
            UpiParseResult.Failure(UpiParseError.MISSING_PAYEE),
            UpiParser.parse("upi://pay?am=10")
        )
        assertEquals(
            UpiParseResult.Failure(UpiParseError.INVALID_PAYEE),
            UpiParser.parse("upi://pay?pa=not-a-vpa")
        )
    }

    @Test
    fun rejectsInvalidAmountsAndCurrency() {
        assertEquals(
            UpiParseResult.Failure(UpiParseError.INVALID_AMOUNT),
            UpiParser.parse("upi://pay?pa=a@b&am=0")
        )
        assertEquals(
            UpiParseResult.Failure(UpiParseError.INVALID_AMOUNT),
            UpiParser.parse("upi://pay?pa=a@b&am=abc")
        )
        assertEquals(
            UpiParseResult.Failure(UpiParseError.UNSUPPORTED_CURRENCY),
            UpiParser.parse("upi://pay?pa=a@b&cu=USD")
        )
    }

    @Test
    fun buildsEncodedPaymentUri() {
        val uri = UpiParser.buildPayUri(
            payeeAddress = "shop@okhdfcbank",
            payeeName = "Corner Shop",
            amountPaise = 12_550,
            note = "Tea & snacks",
        )
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=shop%40okhdfcbank"))
        assertTrue(uri.contains("pn=Corner%20Shop"))
        assertTrue(uri.contains("am=125.50"))
        assertTrue(uri.contains("cu=INR"))
        assertTrue(uri.contains("tn=Tea%20%26%20snacks"))
    }

    @Test
    fun roundTripsBuiltUri() {
        val uri = UpiParser.buildPayUri(
            payeeAddress = "merchant@okaxis",
            payeeName = "Merchant",
            amountPaise = 99_900,
            note = "Order 42",
        )
        val parsed = UpiParser.parse(uri)
        assertTrue(parsed is UpiParseResult.Success)
        val request = (parsed as UpiParseResult.Success).request
        assertEquals("merchant@okaxis", request.payeeAddress)
        assertEquals("Merchant", request.payeeName)
        assertEquals(99_900L, request.amountPaise)
        assertEquals("Order 42", request.transactionNote)
    }

    @Test
    fun plausibilityCheckNeedsOneAtSign() {
        assertTrue(UpiParser.isPlausibleUpiId("a@b"))
        assertFalse(UpiParser.isPlausibleUpiId("a@@b"))
        assertFalse(UpiParser.isPlausibleUpiId("@b"))
        assertFalse(UpiParser.isPlausibleUpiId("a@"))
        assertFalse(UpiParser.isPlausibleUpiId("a b@c"))
        assertNotNull(UpiParser.parse("upi://pay?pa=a@b&am=1"))
    }
}
