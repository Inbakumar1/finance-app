package com.inbakumar.finance.core.accounts

/**
 * P1 (1.1): each bank's own number for a balance check, so Don needs to type nothing. A missed call
 * from his registered phone gets the balance back by SMS, which the app already reads. Only numbers
 * read on the bank's own website are listed (checked Dec 2026); a bank not listed keeps the number
 * Don types himself.
 *
 * Sources (bank websites):
 * - SBI: sbi.bank.in, "SBI Quick Missed Call Banking" (missed call or SMS "BAL")
 * - ICICI Bank: help.icicibank.com (missed call)
 * - Axis Bank: axisbank.com, "Toll free Axis dial" (missed call, English line)
 * - Kotak Mahindra Bank: kotak.bank.in help centre, "How can I check my account balance" (missed call)
 */
object BalanceLines {
    data class Line(val bank: String, val missedCall: String, val smsText: String? = null)

    private val lines = listOf(
        Line("SBI", "09223766666", smsText = "BAL") to listOf("sbi", "state bank"),
        Line("ICICI Bank", "9594612612") to listOf("icici"),
        Line("Axis Bank", "18004195959") to listOf("axis"),
        Line("Kotak Mahindra Bank", "18002740110") to listOf("kotak"),
    )

    /** The line for [bank] as an SMS or Don names it, or null when the bank isn't listed. Card companies are left out. */
    fun forBank(bank: String?): Line? {
        val b = bank?.lowercase()?.trim()?.ifEmpty { null } ?: return null
        if (b.contains("card")) return null
        val words = b.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
        return lines.firstOrNull { (_, keys) -> keys.any { k -> if (' ' in k) b.contains(k) else k in words } }?.first
    }
}
