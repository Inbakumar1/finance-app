package com.inbakumar.finance.core.suggest

/**
 * #106: which categories to offer first for a spend, worked out on the phone from Don's own
 * earlier choices. Plain, explainable rules, each with the reason shown beside the suggestion:
 *  1. the category he gave this shop before (strongest),
 *  2. the ones he picks for spends of a similar amount at a similar time of day,
 *  3. the ones he used most in the last 90 days.
 */
object CategorySuggester {
    /** One earlier spend that has a category. [shopKey] is the shop name in lower case, or null. */
    data class Past(val shopKey: String?, val category: String, val amountPaise: Long, val hour: Int, val ageDays: Int)

    data class Suggestion(val category: String, val reason: String)

    private const val SHOP_WEIGHT = 1000
    private const val SIMILAR_WEIGHT = 5
    private const val SIMILAR_AMOUNT = 0.30
    private const val SIMILAR_HOURS = 2
    private const val SIMILAR_DAYS = 180
    private const val RECENT_DAYS = 90

    fun suggest(past: List<Past>, shopKey: String?, amountPaise: Long, hour: Int, limit: Int = 4): List<Suggestion> {
        val key = shopKey?.trim()?.lowercase()?.ifEmpty { null }
        class Tally { var shop = 0; var similar = 0; var recent = 0 }
        val tally = LinkedHashMap<String, Tally>()
        for (p in past) {
            val c = p.category.trim()
            if (c.isEmpty() || c.equals(UNCATEGORISED, ignoreCase = true)) continue
            val t = tally.getOrPut(c) { Tally() }
            if (key != null && p.shopKey?.trim()?.lowercase() == key) t.shop++
            if (p.ageDays <= SIMILAR_DAYS && similarAmount(p.amountPaise, amountPaise) && nearHour(p.hour, hour)) t.similar++
            if (p.ageDays <= RECENT_DAYS) t.recent++
        }
        return tally.entries
            .map { (c, t) -> Triple(c, t, t.shop * SHOP_WEIGHT + t.similar * SIMILAR_WEIGHT + t.recent) }
            .filter { it.third > 0 }
            .sortedWith(compareByDescending<Triple<String, Tally, Int>> { it.third }.thenBy { it.first.lowercase() })
            .take(limit)
            .map { (c, t, _) ->
                val reason = when {
                    t.shop > 0 -> "You chose $c for this shop ${times(t.shop)}"
                    t.similar > 0 -> "Your usual pick for similar spends"
                    else -> "Used ${times(t.recent)} in the last 90 days"
                }
                Suggestion(c, reason)
            }
    }

    /** Suggestions first, then every other category A to Z. */
    fun ordered(all: List<String>, suggestions: List<Suggestion>): List<String> {
        val first = suggestions.map { it.category }.filter { s -> all.any { it.equals(s, ignoreCase = true) } }
        return first + all.filter { c -> first.none { it.equals(c, ignoreCase = true) } }.sortedBy { it.lowercase() }
    }

    private fun similarAmount(a: Long, b: Long): Boolean {
        if (a <= 0 || b <= 0) return false
        return kotlin.math.abs(a - b) <= SIMILAR_AMOUNT * maxOf(a, b)
    }

    private fun nearHour(a: Int, b: Int): Boolean {
        val d = kotlin.math.abs(a - b) % 24
        return minOf(d, 24 - d) <= SIMILAR_HOURS
    }

    private fun times(n: Int) = if (n == 1) "once" else "$n times"

    private const val UNCATEGORISED = "Uncategorised"
}
