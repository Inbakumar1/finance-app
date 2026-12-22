package com.inbakumar.finance.core.health

/**
 * Bank balance check (T25): between two balances the bank's own SMS gave for one account, the entries
 * Aagaaru holds for that account should explain the change. A gap means an entry is missing, doubled
 * or has the wrong amount. It only reports; nothing is changed.
 */
object BalanceCheck {
    /** A balance (or a card's available limit) the bank gave at [atMillis]. */
    data class Reading(val atMillis: Long, val paise: Long)

    /** One entry on the account: [signedPaise] is negative for money out, positive for money in. */
    data class Move(val atMillis: Long, val signedPaise: Long)

    data class Gap(
        val fromMillis: Long,
        val toMillis: Long,
        /** How the bank's balance changed between the two readings. */
        val bankChangePaise: Long,
        /** How Aagaaru's entries say it should have changed. */
        val entriesPaise: Long,
    ) {
        val unexplainedPaise: Long get() = bankChangePaise - entriesPaise
    }

    /** Differences of a rupee or less are rounding by the bank, not a missing entry. */
    const val TOLERANCE_PAISE = 100L

    /**
     * Gaps between consecutive readings, oldest first. The entry on the SMS that gave a reading is in that
     * reading's balance, so moves count from just after one reading up to and including the next.
     */
    fun check(readings: List<Reading>, moves: List<Move>): List<Gap> {
        val sorted = readings.sortedBy { it.atMillis }.distinctBy { it.atMillis }
        return sorted.zipWithNext().mapNotNull { (a, b) ->
            val entries = moves.filter { it.atMillis > a.atMillis && it.atMillis <= b.atMillis }.sumOf { it.signedPaise }
            val gap = Gap(a.atMillis, b.atMillis, b.paise - a.paise, entries)
            gap.takeIf { kotlin.math.abs(it.unexplainedPaise) > TOLERANCE_PAISE }
        }
    }
}
