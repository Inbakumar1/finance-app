package com.inbakumar.finance.core.insights

import kotlin.math.abs

/** One spend as the subscription finder needs it. */
data class Charge(val timeMillis: Long, val amountPaise: Long, val merchant: String)

/**
 * A charge that comes back about every month at about the same amount.
 * [priceUp] is true when the latest charge is more than 5% (and ₹10) above the one before.
 */
data class Subscription(
    val merchant: String,
    val lastAmountPaise: Long,
    val previousAmountPaise: Long,
    val lastMillis: Long,
    val nextMillis: Long,
    val months: Int,
    val priceUp: Boolean,
)

/**
 * Finds subscriptions in spending history, on the phone. A subscription here is the same shop
 * charging about the same amount (within 25%) 3 or more times, each 25 to 35 days apart, with the
 * last charge in the past 45 days. Shops Don pays often (a café, a grocer) are left out: they
 * charge many times between the monthly ones.
 */
object Subscriptions {
    private const val DAY = 86_400_000L

    fun find(charges: List<Charge>, nowMillis: Long): List<Subscription> =
        charges.filter { it.amountPaise > 0 && it.merchant.isNotBlank() }
            .groupBy { key(it.merchant) }
            .filterKeys { it.length >= 2 }
            .mapNotNull { (_, list) -> fromOneShop(list.sortedBy { it.timeMillis }, nowMillis) }
            .sortedBy { it.nextMillis }

    /** Shop names match without case, spacing or masked digits: "NETFLIX ••1234" and "Netflix" are one. */
    fun key(merchant: String): String =
        merchant.lowercase().replace(Regex("""••\d+|\d{4,}"""), "").replace(Regex("""[^a-z0-9@]+"""), " ").trim()

    private fun fromOneShop(sorted: List<Charge>, nowMillis: Long): Subscription? {
        val last = sorted.last()
        if (nowMillis - last.timeMillis > 45 * DAY) return null
        val run = ArrayList<Charge>().apply { add(last) }
        for (c in sorted.dropLast(1).asReversed()) {
            val head = run.last()
            val gapDays = (head.timeMillis - c.timeMillis) / DAY
            when {
                gapDays < 25 -> continue
                gapDays <= 35 && similar(c.amountPaise, head.amountPaise) -> run.add(c)
                else -> break
            }
        }
        if (run.size < 3) return null
        val first = run.last().timeMillis
        // Many other charges at the same shop in the same months: a regular shop, not a subscription.
        val others = sorted.count { it.timeMillis >= first } - run.size
        if (others > run.size) return null
        val gaps = run.zipWithNext { a, b -> a.timeMillis - b.timeMillis }.sorted()
        val usualGap = gaps[gaps.size / 2]
        val previous = run[1].amountPaise
        val rise = last.amountPaise - previous
        return Subscription(
            merchant = last.merchant,
            lastAmountPaise = last.amountPaise,
            previousAmountPaise = previous,
            lastMillis = last.timeMillis,
            nextMillis = last.timeMillis + usualGap,
            months = run.size,
            priceUp = rise >= 1_000 && rise * 20 > previous,
        )
    }

    private fun similar(a: Long, b: Long): Boolean = abs(a - b) * 4 <= maxOf(a, b)
}
