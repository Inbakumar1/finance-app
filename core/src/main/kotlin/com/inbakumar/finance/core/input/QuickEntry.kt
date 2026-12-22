package com.inbakumar.finance.core.input

/**
 * Automation (#86): a line another app shares to Aagaaru, such as "250 food at cafe", "spent ₹1,200
 * on groceries at Big Basket" or "received 5000 salary". Read into a draft for Add spend; the user
 * still checks it and presses Save, so nothing is added by another app alone.
 */
object QuickEntry {
    data class Draft(
        val amountPaise: Long,
        val moneyIn: Boolean,
        /** A word that may be a category; the screen keeps it only when it matches one. */
        val category: String?,
        val merchant: String?,
    )

    private val amountRe = Regex("""(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)\s*(k\b)?""", RegexOption.IGNORE_CASE)
    private val inWords = Regex("""\b(received|got|credited|income|salary|refund|cashback|earned)\b""", RegexOption.IGNORE_CASE)
    private val atRe = Regex("""\b(?:at|from|to|@)\s+(.+?)\s*(?:$|\bfor\b|\bon\b|[.,;])""", RegexOption.IGNORE_CASE)
    private val filler = setOf(
        "add", "spent", "spend", "paid", "pay", "bought", "for", "on", "of", "rs", "inr", "rupees", "a", "an", "the",
        "received", "got", "credited", "income", "earned", "today", "yesterday", "expense", "please", "my", "in", "and",
    )

    fun parse(text: String): Draft? {
        val clean = text.replace(Regex("""\s+"""), " ").trim().take(300)
        val m = amountRe.findAll(clean).firstOrNull { it.groupValues[1].any(Char::isDigit) } ?: return null
        var paise = toPaise(m.groupValues[1]) ?: return null
        if (m.groupValues[2].isNotEmpty()) paise = com.inbakumar.finance.core.model.Money.timesOrNull(paise, 1000) ?: return null
        if (paise <= 0 || paise > 10_000_000_00L) return null
        val moneyIn = inWords.containsMatchIn(clean)
        val merchant = atRe.find(clean.removeRange(m.range))?.groupValues?.get(1)?.trim()
            ?.trimEnd('.', ',')?.take(40)?.ifEmpty { null }
        val rest = clean.removeRange(m.range).let { r -> merchant?.let { r.replace(it, " ", ignoreCase = true) } ?: r }
        val category = Regex("""[A-Za-z]{3,}""").findAll(rest).map { it.value }
            .firstOrNull { it.lowercase() !in filler && it.lowercase() !in setOf("at", "from", "to") }
        return Draft(paise, moneyIn, category, merchant)
    }

    private fun toPaise(text: String): Long? = com.inbakumar.finance.core.model.Money.exactPaise(text)
}
