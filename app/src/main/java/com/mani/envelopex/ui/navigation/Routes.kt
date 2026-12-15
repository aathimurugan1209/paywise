package com.mani.envelopex.ui.navigation

object Routes {
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"

    const val ENVELOPES = "envelopes"
    const val TRANSFERS = "transfers"
    const val NEW_CYCLE = "new_cycle"
    const val PENDING = "pending"
    const val PAY_PICKER = "pay_picker"
    const val MANUAL = "manual?expenseId={expenseId}"
    const val SCANNER = "scanner/{envelopeId}"
    const val AMOUNT = "amount/{envelopeId}?qr={qr}"

    fun manual(expenseId: String? = null): String = "manual?expenseId=${expenseId.orEmpty()}"
    fun scanner(envelopeId: String): String = "scanner/$envelopeId"
    fun amount(envelopeId: String, qr: String): String {
        val encoded = java.net.URLEncoder.encode(qr, "UTF-8").replace("+", "%20")
        return "amount/$envelopeId?qr=$encoded"
    }
}
