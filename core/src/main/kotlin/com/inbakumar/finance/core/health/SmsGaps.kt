package com.inbakumar.finance.core.health

/**
 * Missing SMS check (G1): a bank that usually sends SMS every few days but has been silent much longer
 * may have stopped reaching the phone (a changed number, a blocked sender, a phone cleaner app, or a
 * bank that stopped small alerts). It only reports; Don decides.
 */
object SmsGaps {
    data class Gap(val bank: String, val fromMillis: Long, val toMillis: Long) {
        val days: Long get() = (toMillis - fromMillis) / DAY
    }

    const val DAY = 86_400_000L

    /** Fewer SMS than this in the window tells too little about a bank's usual pace. */
    const val MIN_MESSAGES = 8

    /**
     * Silences per bank longer than both 7 days and 4 times that bank's usual gap, in the SMS received
     * from [fromMillis] to [nowMillis]. The silence up to now counts too.
     */
    fun find(received: List<Pair<String, Long>>, fromMillis: Long, nowMillis: Long): List<Gap> =
        received.filter { it.second in fromMillis..nowMillis }.groupBy({ it.first }, { it.second }).flatMap { (bank, times) ->
            if (times.size < MIN_MESSAGES) return@flatMap emptyList()
            val sorted = times.sorted()
            val gaps = sorted.zipWithNext { a, b -> b - a }
            val usual = gaps.sorted()[gaps.size / 2]
            val limit = maxOf(7 * DAY, 4 * usual)
            (sorted.zipWithNext() + (sorted.last() to nowMillis))
                .filter { (a, b) -> b - a > limit }
                .map { (a, b) -> Gap(bank, a, b) }
        }.sortedByDescending { it.toMillis }
}
