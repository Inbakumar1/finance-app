package com.inbakumar.finance.core.rewards

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Reward rules are data, not code: when a bank changes its terms, edit the JSON and its dates.
 * Every card names its sources, the date they were read and how sure we are.
 */
@Serializable
data class RewardRuleBook(
    val draftDate: String,
    val status: String,
    val cycleNote: String,
    val cards: List<CardRules>,
)

@Serializable
enum class Confidence { HIGH, MEDIUM, LOW }

@Serializable
enum class Channel { ONLINE, OFFLINE, UPI }

@Serializable
data class CardRules(
    val id: String,
    val name: String,
    val issuer: String,
    /** False until Don confirms he holds exactly this variant. */
    val variantConfirmed: Boolean,
    val confidence: Confidence,
    /** What one earned unit is worth in rupees (1.0 for cashback). */
    val unitValueRupees: Double,
    val unitValueConfirmed: Boolean,
    val unitName: String,
    val annualFeeRupees: Int? = null,
    val feeWaiverSpendRupees: Int? = null,
    val effectiveFrom: String? = null,
    val exclusions: Set<String> = emptySet(),
    val earn: List<EarnRule> = emptyList(),
    val caps: List<Cap> = emptyList(),
    val milestones: List<Milestone> = emptyList(),
    val sources: List<Source> = emptyList(),
    val notes: List<String> = emptyList(),
)

@Serializable
data class EarnRule(
    val id: String,
    /** Units earned per ₹100 (5.0 = 5% cashback, or 5 points per ₹100). */
    val unitsPer100: Double,
    val channel: Channel? = null,
    val merchantGroup: String? = null,
    val category: String? = null,
    /** Only applies when this profile flag is on, e.g. "amazon_prime". */
    val profileFlag: String? = null,
    /** Rules sharing a capKey share one cap. */
    val capKey: String? = null,
    /** When the cap is used up, does the rest earn at the next matching (base) rule? */
    val fallThroughAtCap: Boolean = true,
)

@Serializable
data class Cap(
    val key: String,
    /** Fixed cap in units per cycle. */
    val maxUnits: Double? = null,
    /** Cap as a multiple of what another rule earned in the same cycle (telecom card). */
    val relativeToRule: String? = null,
    val multiple: Double? = null,
)

@Serializable
data class Milestone(
    val id: String,
    val spendRupees: Int,
    val rewardUnits: Double,
    val description: String,
    val excludedCategories: Set<String> = emptySet(),
)

@Serializable
data class Source(val title: String, val url: String? = null, val read: String, val effective: String? = null)

object RewardRuleLoader {
    private val json = Json { ignoreUnknownKeys = false }

    fun parse(text: String): RewardRuleBook = json.decodeFromString(RewardRuleBook.serializer(), text)

    /**
     * Made-up cards for tests and screen previews only. Don's own card rules are never in the app
     * or the repo: he adds his rules file on the phone, and the app keeps it there.
     */
    /** Common Indian cards from the banks' public pages (#90), each with its source and read date. */
    fun catalogue(): RewardRuleBook {
        val stream = RewardRuleLoader::class.java.getResourceAsStream("/rewards/card-catalogue.json")
            ?: error("Card list missing")
        return parse(stream.bufferedReader().use { it.readText() })
    }

    fun sample(): RewardRuleBook {
        val stream = RewardRuleLoader::class.java.getResourceAsStream("/rewards/sample-card-rules.json")
            ?: error("Sample card rules missing")
        return parse(stream.bufferedReader().use { it.readText() })
    }
}
