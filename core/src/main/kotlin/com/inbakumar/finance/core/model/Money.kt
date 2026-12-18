package com.inbakumar.finance.core.model

import java.math.BigDecimal
import java.math.RoundingMode

/** Money is kept as whole paise so sums never drift the way doubles do. */
object Money {
    /** Parses "1234.5", "-45.00" or "1,234.50" into paise. Returns null for blank or malformed text. */
    fun parsePaise(text: String?): Long? {
        val cleaned = text?.trim()?.replace(",", "") ?: return null
        if (cleaned.isEmpty()) return null
        return try {
            BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    fun format(paise: Long): String {
        val rupees = BigDecimal.valueOf(paise).movePointLeft(2)
        return "₹" + rupees.setScale(2, RoundingMode.UNNECESSARY).toPlainString()
    }
}
