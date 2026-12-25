package com.inbakumar.finance.core.classify

/**
 * P16a (1.1): tells money put into an investment (a SIP, a fund, a broker, PPF or NPS) from a spend,
 * by the payee's name and the note. Such money leaves the account but is saved, so it is never
 * counted as spending. Words are matched whole, so a shop whose name merely contains "sip" is not one.
 */
object InvestmentRule {
    /** Phrases that sit inside a payee's name. */
    private val inside = listOf(
        "mutual fund", "mutualfund", "bse star", "bsestar", "nse mfss", "nsemfss", "nse clearing", "indian clearing corp",
        "cams", "kfintech", "kfin tech", "zerodha", "groww", "angel one", "angelone", "angel broking", "upstox",
        "indmoney", "kuvera", "paytm money", "nps trust", "protean", "public provident", "sip debit", "sip instalment",
        "systematic investment",
    )

    /** Whole words that mark an investment. */
    private val whole = setOf("sip", "mf", "ppf", "nps", "nsccl", "iccl", "etmoney")

    fun isInvestment(merchant: String?, note: String?): Boolean =
        listOfNotNull(merchant, note).any { matches(it) }

    private fun matches(text: String): Boolean {
        val t = text.lowercase()
        if (inside.any { t.contains(it) }) return true
        val words = t.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return words.any { it in whole }
    }
}
