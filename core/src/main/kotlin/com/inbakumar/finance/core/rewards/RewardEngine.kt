package com.inbakumar.finance.core.rewards

import kotlin.math.min

/**
 * A spend as the app knows it. Bank SMS carry no merchant category code, so [category] and
 * [merchantGroup] come from the alias table and are guesses; results are estimates to check
 * against the statement.
 */
data class Spend(
    val id: String,
    val amountPaise: Long,
    val channel: Channel,
    val category: String = "OTHER",
    val merchantGroup: String? = null,
)

data class SpendEstimate(val spendId: String, val units: Double, val ruleId: String?, val excluded: Boolean)

data class CycleEstimate(
    val cardId: String,
    val perSpend: List<SpendEstimate>,
    val milestoneUnits: Double,
    val totalUnits: Double,
    val totalValuePaise: Long,
    val reachedMilestones: List<String>,
)

class RewardEngine(private val profileFlags: Set<String> = emptySet()) {

    /** Estimates one statement cycle for one card. Spends must be in time order. */
    fun estimateCycle(card: CardRules, spends: List<Spend>): CycleEstimate {
        val fixedCaps = card.caps.filter { it.maxUnits != null }.associate { it.key to it.maxUnits!! }
        val used = HashMap<String, Double>()
        val perRule = HashMap<String, Double>()
        val raw = ArrayList<SpendEstimate>()

        for (s in spends) {
            var rupees = s.amountPaise / 100.0
            val candidates = card.earn
                .filter { matches(it, s) }
                .sortedByDescending { specificity(it) }
            val strongest = candidates.firstOrNull()
            val excluded = s.category in card.exclusions && (strongest?.merchantGroup == null)
            if (excluded || candidates.isEmpty()) {
                raw += SpendEstimate(s.id, 0.0, null, excluded)
                continue
            }
            var units = 0.0
            var firstRule: String? = null
            for (rule in candidates) {
                if (rupees <= 0.0) break
                val want = rupees * rule.unitsPer100 / 100.0
                val cap = rule.capKey?.let { fixedCaps[it] }
                val room = if (cap == null) Double.MAX_VALUE else (cap - (used[rule.capKey] ?: 0.0)).coerceAtLeast(0.0)
                val got = min(want, room)
                if (got > 0) {
                    units += got
                    firstRule = firstRule ?: rule.id
                    perRule.merge(rule.id, got, Double::plus)
                    rule.capKey?.let { used.merge(it, got, Double::plus) }
                }
                // Whatever the cap cut off falls through to the next, less specific rule, unless the
                // bank caps the whole category (partner brand grocery, utility and so on).
                rupees = if (want > 0 && got < want && rule.fallThroughAtCap) rupees * (1 - got / want) else 0.0
            }
            raw += SpendEstimate(s.id, units, firstRule, false)
        }

        // Caps that depend on what another rule earned (telecom card: Airtel cashback <= 2x base).
        val perSpend = applyRelativeCaps(card, raw, perRule)

        var milestoneUnits = 0.0
        val reached = ArrayList<String>()
        for (m in card.milestones) {
            val eligible = spends.filter { it.category !in m.excludedCategories }.sumOf { it.amountPaise } / 100.0
            if (eligible >= m.spendRupees) {
                milestoneUnits += m.rewardUnits
                reached += m.id
            }
        }
        val total = perSpend.sumOf { it.units } + milestoneUnits
        return CycleEstimate(card.id, perSpend, milestoneUnits, total, Math.round(total * card.unitValueRupees * 100), reached)
    }

    private fun applyRelativeCaps(card: CardRules, raw: List<SpendEstimate>, perRule: Map<String, Double>): List<SpendEstimate> {
        val relative = card.caps.filter { it.relativeToRule != null && it.multiple != null }
        if (relative.isEmpty()) return raw
        val scaleByRule = HashMap<String, Double>()
        for (cap in relative) {
            val limit = (perRule[cap.relativeToRule] ?: 0.0) * cap.multiple!!
            val rulesOnCap = card.earn.filter { it.capKey == cap.key }.map { it.id }
            val earned = rulesOnCap.sumOf { perRule[it] ?: 0.0 }
            val scale = if (earned <= limit || earned == 0.0) 1.0 else limit / earned
            rulesOnCap.forEach { scaleByRule[it] = scale }
        }
        return raw.map { e -> e.ruleId?.let { scaleByRule[it] }?.let { e.copy(units = e.units * it) } ?: e }
    }

    private fun matches(rule: EarnRule, s: Spend): Boolean =
        (rule.channel == null || rule.channel == s.channel) &&
            (rule.merchantGroup == null || rule.merchantGroup == s.merchantGroup) &&
            (rule.category == null || rule.category == s.category) &&
            (rule.profileFlag == null || rule.profileFlag in profileFlags)

    private fun specificity(rule: EarnRule): Int =
        (if (rule.merchantGroup != null) 4 else 0) + (if (rule.category != null) 2 else 0) +
            (if (rule.channel != null) 1 else 0) + (if (rule.profileFlag != null) 1 else 0)
}
