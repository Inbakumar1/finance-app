package com.inbakumar.finance.core.classify

/**
 * Whether a spend is part of Don's normal month (Regular), a one-off (Exceptional), or not
 * decided yet (Unclassified). Only spends get a class: transfers, card bill payments and money in
 * are never part of these totals.
 */
enum class Regularity(val label: String) {
    REGULAR("Regular"), EXCEPTIONAL("Exceptional"), UNCLASSIFIED("Unclassified");

    companion object {
        fun from(name: String?): Regularity? = entries.firstOrNull { it.name == name }

        /**
         * Don's own choice wins, then a rule for the shop, then the rule for the category.
         * With none of them the spend stays Unclassified: nothing is guessed.
         */
        fun resolve(own: Regularity?, shopRule: Regularity?, categoryRule: Regularity?): Regularity =
            own?.takeIf { it != UNCLASSIFIED } ?: shopRule ?: categoryRule ?: UNCLASSIFIED
    }
}

/** One month split into the three classes. [check] holds whenever the split adds up to the total. */
data class RegularitySplit(
    val regularPaise: Long,
    val exceptionalPaise: Long,
    val unclassifiedPaise: Long,
    val totalPaise: Long,
    val unclassifiedCount: Int,
) {
    /** Regular + Exceptional + Unclassified always equals the month's spend total. */
    val check: Boolean get() = regularPaise + exceptionalPaise + unclassifiedPaise == totalPaise

    companion object {
        /** Splits spends given as (amount, class). [totalPaise] is the month total worked out separately, to check against. */
        fun of(spends: List<Pair<Long, Regularity>>, totalPaise: Long = spends.sumOf { it.first }): RegularitySplit {
            var r = 0L; var e = 0L; var u = 0L; var uc = 0
            for ((amount, cls) in spends) when (cls) {
                Regularity.REGULAR -> r += amount
                Regularity.EXCEPTIONAL -> e += amount
                Regularity.UNCLASSIFIED -> { u += amount; uc++ }
            }
            return RegularitySplit(r, e, u, totalPaise, uc)
        }
    }
}
