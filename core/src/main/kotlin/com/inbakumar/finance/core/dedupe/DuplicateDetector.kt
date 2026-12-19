package com.inbakumar.finance.core.dedupe

import com.inbakumar.finance.core.model.Transaction
import java.time.Duration

/**
 * Flags likely double entries, e.g. one card swipe that arrived as both an SMS and a notification.
 *
 * Two spends are a likely pair when they share the account's last 4 digits and amount and fall within
 * [window]. A matching bank reference number makes the pair certain; different reference numbers
 * mean two real payments, so the pair is dropped. The app shows pairs in the review inbox and
 * never deletes on its own.
 */
class DuplicateDetector(private val window: Duration = Duration.ofMinutes(WINDOW_MINUTES)) {
    companion object {
        /** One window for every duplicate check in the app: the Review screen, SMS reading and the other app cleanup. */
        const val WINDOW_MINUTES: Long = 10
        const val WINDOW_MILLIS: Long = WINDOW_MINUTES * 60_000
    }


    data class Pair(val first: Transaction, val second: Transaction, val certain: Boolean)

    fun findPairs(transactions: List<Transaction>): List<Pair> {
        val pairs = ArrayList<Pair>()
        transactions
            .filter { it.kind.isSpend && it.accountLast4 != null }
            .groupBy { it.accountLast4 to it.amountPaise }
            .values
            .forEach { group ->
                val sorted = group.sortedBy { it.time }
                for (i in sorted.indices) {
                    for (j in i + 1 until sorted.size) {
                        val a = sorted[i]
                        val b = sorted[j]
                        if (Duration.between(a.time, b.time) > window) break
                        val refA = a.referenceNo
                        val refB = b.referenceNo
                        when {
                            refA != null && refB != null && refA != refB -> Unit
                            refA != null && refA == refB -> pairs += Pair(a, b, certain = true)
                            else -> pairs += Pair(a, b, certain = false)
                        }
                    }
                }
            }
        return pairs
    }
}
