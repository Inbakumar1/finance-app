package com.inbakumar.finance.core.report

/**
 * Compare-only check against another app's backup file (F25, T2): which entries each side holds that
 * the other doesn't. Nothing is imported or changed; it only pairs entries up.
 *
 * Entries pair when the amount is the same and the times are close: first within [CLOSE_MS] (the same
 * bank SMS read by both apps), then within [NEAR_MS] (an entry typed by hand a day later). Each entry
 * pairs at most once, nearest first.
 */
object CrossCheck {
    data class Item(val timeMillis: Long, val amountPaise: Long)

    data class Result(val onlyMine: List<Int>, val onlyOther: List<Int>, val paired: Int)

    const val CLOSE_MS = 10L * 60_000
    const val NEAR_MS = 2L * 86_400_000

    fun compare(mine: List<Item>, other: List<Item>): Result {
        val freeOther = other.indices.groupBy { other[it].amountPaise }.mapValues { (_, v) -> v.toMutableList() }
        val pairedMine = BooleanArray(mine.size)
        val usedOther = BooleanArray(other.size)
        for (window in listOf(CLOSE_MS, NEAR_MS)) {
            for (i in mine.indices.sortedBy { mine[it].timeMillis }) {
                if (pairedMine[i]) continue
                val candidates = freeOther[mine[i].amountPaise] ?: continue
                val best = candidates.filter { !usedOther[it] && kotlin.math.abs(other[it].timeMillis - mine[i].timeMillis) <= window }
                    .minByOrNull { kotlin.math.abs(other[it].timeMillis - mine[i].timeMillis) } ?: continue
                usedOther[best] = true
                pairedMine[i] = true
            }
        }
        return Result(
            onlyMine = mine.indices.filter { !pairedMine[it] },
            onlyOther = other.indices.filter { !usedOther[it] },
            paired = pairedMine.count { it },
        )
    }
}
