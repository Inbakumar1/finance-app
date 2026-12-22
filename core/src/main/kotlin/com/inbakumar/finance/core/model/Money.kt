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

    /** The largest amount Aagaaru takes from any text: ₹100 crore. Anything bigger is a misread. */
    const val MAX_PAISE: Long = 1_000_000_000L * 100

    /**
     * The one exact parser for amounts read from bank SMS, quick entry and bank CSV (second audit
     * Y5, Y7): digits with optional commas and an optional decimal part, rounded half up to paise.
     * Returns null for anything else, and for amounts over [MAX_PAISE], instead of wrapping round
     * or cutting digits off.
     */
    fun exactPaise(text: String?): Long? {
        val cleaned = text?.trim()?.replace(",", "")?.trimEnd('.') ?: return null
        if (!amountRe.matches(cleaned)) return null
        return try {
            val p = BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP).movePointRight(2)
            if (p > BigDecimal.valueOf(MAX_PAISE)) null else p.longValueExact()
        } catch (e: NumberFormatException) {
            null
        } catch (e: ArithmeticException) {
            null
        }
    }

    /** [paise] times [factor], or null when the answer would pass [MAX_PAISE]. */
    fun timesOrNull(paise: Long, factor: Long): Long? {
        val r = try { Math.multiplyExact(paise, factor) } catch (e: ArithmeticException) { return null }
        return if (r > MAX_PAISE || r < -MAX_PAISE) null else r
    }

    private val amountRe = Regex("""\d{1,30}(\.\d{1,10})?""")

    /** [paise] rounded to the nearest whole rupee (half a rupee rounds up), still in paise. */
    fun roundToRupee(paise: Long): Long = Math.floorDiv(paise + 50, 100) * 100

    /** "₹1,23,456.50": Indian grouping (last three digits, then pairs), always two decimals. */
    fun format(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = BigDecimal.valueOf(paise).abs().movePointLeft(2).setScale(2, RoundingMode.UNNECESSARY).toPlainString()
        val whole = abs.substringBefore('.')
        val fraction = abs.substringAfter('.')
        return sign + "₹" + groupIndian(whole) + "." + fraction
    }

    private fun groupIndian(digits: String): String {
        if (digits.length <= 3) return digits
        val head = digits.dropLast(3)
        val pairs = head.reversed().chunked(2).joinToString(",").reversed()
        return pairs + "," + digits.takeLast(3)
    }
}
