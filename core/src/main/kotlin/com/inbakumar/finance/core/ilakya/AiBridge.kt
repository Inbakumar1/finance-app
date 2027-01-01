package com.inbakumar.finance.core.ilakya

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * P6 (1.2.0): the two-way bridge with Don's AI, through the two files Aagaaru already shares.
 *
 *  - Questions go out in the daily summary: shops with no category, shop names the bank gave only in
 *    code, and pairs that may be the same spend, with the category list Aagaaru accepts.
 *  - Answers come back in the morning email file, under "ai". Aagaaru uses an answer only when the AI
 *    says it is sure, when the category is one of its own, and when the question is still open.
 *    Amounts are never changed and nothing is deleted. Every change can be undone.
 */
object AiBridge {
    /** A shop with spends but no category: its key (the name in lower case), its name and how many spends. */
    data class ShopQuestion(val key: String, val name: String, val spends: Int)

    /** A bank name that isn't a shop name (a UPI id or bank filler). */
    data class NameQuestion(val key: String, val raw: String)

    /** Two entries that may be one spend: the pair's id and each side in words, with no card digits. */
    data class PairQuestion(val id: Long, val first: String, val second: String)

    data class Questions(
        val categories: List<String>,
        val shops: List<ShopQuestion>,
        val names: List<NameQuestion>,
        val pairs: List<PairQuestion>,
    ) {
        val isEmpty: Boolean get() = shops.isEmpty() && names.isEmpty() && pairs.isEmpty()
    }

    data class CategoryAnswer(val shop: String, val category: String, val sure: Boolean)
    data class NameAnswer(val shop: String, val name: String, val sure: Boolean)
    data class PairAnswer(val pair: Long, val same: Boolean, val sure: Boolean)

    data class Answers(
        val categories: List<CategoryAnswer> = emptyList(),
        val names: List<NameAnswer> = emptyList(),
        val pairs: List<PairAnswer> = emptyList(),
    )

    /** What Aagaaru will change: shop key to category, shop key to name, pair id to same or not. */
    data class Plan(val categories: Map<String, String>, val names: Map<String, String>, val pairs: Map<Long, Boolean>) {
        val size: Int get() = categories.size + names.size + pairs.size
    }

    /** The most of each kind of question sent in one day, so the file stays small. */
    const val MAX_QUESTIONS = 40

    /**
     * Keeps only sure answers to open questions: a category must be one of Aagaaru's own (its spelling is
     * used), a name must be 2 to 40 letters with no digits run, and a pair must still wait.
     */
    fun plan(answers: Answers, categories: List<String>, openShops: Set<String>, openNames: Set<String>, openPairs: Set<Long>): Plan {
        val byLower = categories.associateBy { it.trim().lowercase() }
        val cats = answers.categories.filter { it.sure }.mapNotNull { a ->
            val key = a.shop.trim().lowercase()
            val cat = byLower[a.category.trim().lowercase()]
            if (key in openShops && cat != null) key to cat else null
        }.toMap()
        val names = answers.names.filter { it.sure }.mapNotNull { a ->
            val key = a.shop.trim().lowercase()
            val name = a.name.replace(Regex("""\s+"""), " ").trim()
            val ok = name.length in 2..40 && !Regex("""\d{4,}""").containsMatchIn(name) && name.any { it.isLetter() }
            if (key in openNames && ok) key to name else null
        }.toMap()
        val pairs = answers.pairs.filter { it.sure && it.pair in openPairs }.associate { it.pair to it.same }
        return Plan(cats, names, pairs)
    }

    /** One change the AI's answers made, with what each entry was before, so it can be undone. */
    @Serializable
    data class Change(
        val atMillis: Long,
        /** "category", "name" or "pair". */
        val kind: String,
        /** The shop key or the pair's id. */
        val key: String,
        /** What it became: the category or the name; "same" or "different" for a pair. */
        val after: String,
        val ids: List<Long> = emptyList(),
        val before: List<String?> = emptyList(),
        val undone: Boolean = false,
    )

    /** Changes kept, newest last; at most [MAX_KEPT]. */
    const val MAX_KEPT = 300

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    fun logFromJson(text: String?): List<Change> = text?.let { runCatching { json.decodeFromString<List<Change>>(it) }.getOrNull() } ?: emptyList()
    fun logToJson(list: List<Change>): String = json.encodeToString(list.takeLast(MAX_KEPT))
}
