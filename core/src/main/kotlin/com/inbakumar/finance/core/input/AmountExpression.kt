package com.inbakumar.finance.core.input

import com.inbakumar.finance.core.model.Money

/**
 * The amount keypad's text, such as "120+45.50+10": amounts added together, as on the backup file's
 * keypad with its + key. Only digits, one dot per amount and + are allowed.
 */
object AmountExpression {
    /** The most one entry can hold: ₹99,99,999.99. */
    const val MAX_PAISE: Long = 99_99_999_99

    /** The total in paise, or null when the text is empty, malformed, zero or too big. */
    fun totalPaise(text: String): Long? {
        val parts = text.split('+')
        if (parts.isEmpty() || parts.any { it.isEmpty() }) return null
        var total = 0L
        for (p in parts) {
            if (!p.matches(Regex("""\d{1,8}(\.\d{0,2})?"""))) return null
            val paise = Money.parsePaise(p.removeSuffix(".")) ?: return null
            total += paise
            if (total > MAX_PAISE) return null
        }
        return total.takeIf { it > 0 }
    }

    /**
     * [text] after one key: a digit, ".", "+" or "⌫" (delete). Keys that would make the text
     * malformed are ignored, so the keypad can never show something it can't add up.
     */
    fun press(text: String, key: String): String {
        val last = text.substringAfterLast('+')
        return when (key) {
            "⌫" -> text.dropLast(1)
            "+" -> if (last.isEmpty() || last.endsWith(".")) text else "$text+"
            "." -> when {
                last.contains('.') -> text
                last.isEmpty() -> text + "0."
                else -> "$text."
            }
            else -> {
                if (key.length != 1 || !key[0].isDigit()) return text
                val decimals = last.substringAfter('.', "")
                when {
                    last.contains('.') && decimals.length >= 2 -> text
                    !last.contains('.') && last.length >= 8 -> text
                    last == "0" -> text.dropLast(1) + key
                    else -> text + key
                }
            }
        }
    }
}
