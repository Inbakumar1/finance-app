package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.model.Money

/**
 * The figures on the Aagaaru meter. Money in and money out are each rounded to the rupee once,
 * and the surplus is worked out from those rounded figures, so the three always add up on screen
 * (₹94,260 − ₹81,823 shows ₹12,437, never ₹12,436).
 */
data class MeterFigures(
    val inPaise: Long,
    val outPaise: Long,
    /** Money in minus money out; below zero is a deficit. */
    val surplusPaise: Long,
    /** Money out as a whole percent of money in, or null when nothing came in. */
    val percentSpent: Int?,
) {
    companion object {
        fun of(inPaise: Long, outPaise: Long): MeterFigures {
            val i = Money.roundToRupee(inPaise.coerceAtLeast(0))
            val o = Money.roundToRupee(outPaise.coerceAtLeast(0))
            return MeterFigures(i, o, i - o, Insights.percentOf(o, i))
        }
    }
}
