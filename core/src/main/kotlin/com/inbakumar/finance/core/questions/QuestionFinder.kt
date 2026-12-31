package com.inbakumar.finance.core.questions

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One transaction as the question finder sees it. [kind] and [origin] use the app's names. */
data class QEntry(
    val id: Long,
    val timeMillis: Long,
    val amountPaise: Long,
    val kind: String,
    val merchant: String?,
    val category: String?,
    val origin: String,
    val last4: String?,
)

enum class QuestionKind { FUTURE_DATE, SAME_SPEND_TWICE, SPEND_OR_TRANSFER, UNUSUAL_CATEGORY, BIG_SPEND, SHOP_CATEGORY, DOUBLE_CHARGE, FEE, SALARY, EMAIL_REVIEW, UNKNOWN_SHOP, FOREIGN, DEBIT_CARD }

/** One tap answer. [code] is what the app acts on; [label] is the button's words. */
data class QAnswer(val code: String, val label: String)

/**
 * A question the app asks when it isn't sure (#76). [key] names it, so an answered question is never
 * asked again. [reason] says in a line why it asks. Nothing changes until Don taps an answer.
 */
data class Question(
    val key: String,
    val kind: QuestionKind,
    val entryId: Long,
    val title: String,
    val reason: String,
    val answers: List<QAnswer>,
    val otherId: Long? = null,
    /** For a shop question: the shop, as typed, so the answer can become a rule for it. */
    val merchant: String? = null,
    /** For an unusual-category question: the category this shop usually has. */
    val usualCategory: String? = null,
)

/**
 * Finds what to ask Don about recent entries: a spend or transfer the SMS couldn't tell apart, a new
 * shop with no category, the same spend entered twice, a spend far bigger than usual, a date in the
 * future, or a shop put in a different category from its usual one. All local, all from his own data.
 */
object QuestionFinder {
    const val SPEND = "SPEND"
    const val TRANSFER = "TRANSFER"
    const val CARD_BILL = "CARD_BILL"
    /** 1.1.1 (R4): money out that repaid a loan, or was invested; neither is spending. */
    const val LOAN_EMI = "LOAN_EMI"
    const val INVESTED = "INVESTED"
    const val KEEP = "KEEP"
    const val EDIT = "EDIT"
    const val SAME = "SAME"
    const val DIFFERENT = "DIFFERENT"
    const val EXCEPTIONAL = "EXCEPTIONAL"
    const val USE_USUAL = "USE_USUAL"
    /** Hide the second of two identical charges (C2): it stays in the data, marked as a duplicate. */
    const val HIDE_SECOND = "HIDE_SECOND"
    /** Prefix of a shop question's category answer: "CATEGORY:Food". */
    const val CATEGORY_PREFIX = "CATEGORY:"
    const val PICK = "PICK"
    const val SALARY = "SALARY"
    const val NOT_SALARY = "NOT_SALARY"
    /** Credits from ₹5,000 can be asked about as salary (#124). */
    const val SALARY_MIN_PAISE = 5_000L * 100

    /** One key per shop, from its cleaned name, so spellings of one shop share it (#123). */
    fun shopKey(raw: String): String =
        (com.inbakumar.finance.core.names.ShopName.clean(raw) ?: raw).lowercase().replace(Regex("""[^a-z0-9]+"""), " ").trim()

    private fun isSalary(e: QEntry) =
        e.category?.contains("salary", true) == true || e.merchant?.contains("salary", true) == true

    /** At most this many questions show at a time, so the card never nags (#82: 3, was 5). */
    const val MAX_SHOWN = 3
    /** Fallback window when no start is given; the app asks only about this spending month (#82). */
    const val RECENT_DAYS = 45L

    private const val DAY = 86_400_000L
    private val spendKinds = setOf("EXPENSE")
    private val noCategory = setOf("", "uncategorised", "uncategorized", "misc", "miscellaneous", "others", "other")

    /**
     * @param usual each shop (trimmed, lower case) to its usual category and that category's share of
     *   the shop's spends, only for shops with at least 3 spends.
     * @param typical each category to its median spend, for categories with at least 5 spends.
     * @param suggestions categories to offer for a new shop, most used first.
     */
    fun find(
        entries: List<QEntry>,
        answered: Set<String>,
        usual: Map<String, Pair<String, Double>>,
        typical: Map<String, Long>,
        suggestions: List<String>,
        nowMillis: Long,
        zone: ZoneId,
        limit: Int = MAX_SHOWN,
        sinceMillis: Long = nowMillis - RECENT_DAYS * DAY,
    ): List<Question> {
        val recent = entries.filter { it.timeMillis >= sinceMillis }
        val out = ArrayList<Question>()
        val date = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
        fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).format(date)
        fun add(q: Question) { if (q.key !in answered && out.none { it.key == q.key }) out += q }

        // A date in the future: most likely a typing slip.
        recent.plus(entries.filter { it.timeMillis > nowMillis }).distinctBy { it.id }
            .filter { it.timeMillis > nowMillis + DAY }
            .forEach { e ->
                add(
                    Question(
                        "future:${e.id}", QuestionKind.FUTURE_DATE, e.id,
                        "${rupees(e.amountPaise)}${at(e)} is dated ${day(e.timeMillis)}",
                        "That date hasn't come yet.",
                        listOf(QAnswer(EDIT, "Fix the date"), QAnswer(KEEP, "It's right")),
                    ),
                )
            }

        // The same spend entered by hand and read from the bank.
        val own = recent.filter { it.origin == "manual" && it.kind in spendKinds }
        val bank = recent.filter { it.origin != "manual" && it.kind in spendKinds }
        for (m in own) {
            val twin = bank.firstOrNull { b -> b.amountPaise == m.amountPaise && kotlin.math.abs(b.timeMillis - m.timeMillis) <= DAY }
                ?: continue
            add(
                Question(
                    "twice:${m.id}:${twin.id}", QuestionKind.SAME_SPEND_TWICE, m.id,
                    "${rupees(m.amountPaise)} is in twice",
                    "You added ${rupees(m.amountPaise)}${at(m)} on ${day(m.timeMillis)}, and the bank shows " +
                        "${rupees(twin.amountPaise)}${at(twin)} on ${day(twin.timeMillis)}.",
                    listOf(QAnswer(SAME, "Same spend: remove mine"), QAnswer(DIFFERENT, "Two spends")),
                    otherId = twin.id,
                )
            )
        }

        // C2: the bank charged the same amount at the same shop twice within minutes.
        // 1.1.1 (R3): two bank SMS for the same amount on the same card are both kept, so they are asked about
        // whatever shop they name, and at any amount.
        val charges = recent.filter {
            it.origin != "manual" && it.kind in spendKinds &&
                ((!it.merchant.isNullOrBlank() && it.amountPaise >= DOUBLE_MIN_PAISE) || it.origin == "sms")
        }.sortedBy { it.timeMillis }
        charges.zipWithNext().forEach { (a, b) ->
            val sameShop = !a.merchant.isNullOrBlank() && !b.merchant.isNullOrBlank() &&
                a.merchant.trim().equals(b.merchant.trim(), ignoreCase = true) && a.amountPaise >= DOUBLE_MIN_PAISE
            val twoSms = a.origin == "sms" && b.origin == "sms"
            if (a.amountPaise == b.amountPaise && (sameShop || twoSms) &&
                (a.last4 == null || b.last4 == null || a.last4 == b.last4) && b.timeMillis - a.timeMillis <= DOUBLE_WINDOW_MILLIS
            ) {
                add(
                    Question(
                        "double:${a.id}:${b.id}", QuestionKind.DOUBLE_CHARGE, b.id,
                        "Charged twice${at(b)}?",
                        "${rupees(b.amountPaise)} was taken twice within ${(b.timeMillis - a.timeMillis) / 60_000 + 1} minutes on ${day(b.timeMillis)}. " +
                            "If you paid once, ask the shop or bank for the second back.",
                        listOf(QAnswer(HIDE_SECOND, "Paid once: hide one"), QAnswer(DIFFERENT, "Two spends")),
                        otherId = a.id,
                    ),
                )
            }
        }

        // C2: a fee, penalty or interest charge, worth checking or asking to have waived.
        recent.filter { it.kind in spendKinds && it.origin != "manual" && feeWords.containsMatchIn(it.merchant.orEmpty()) }.forEach { e ->
            add(
                Question(
                    "fee:${e.id}", QuestionKind.FEE, e.id,
                    "A fee of ${rupees(e.amountPaise)} on ${day(e.timeMillis)}",
                    "\"${e.merchant!!.trim()}\" looks like a bank fee or charge. Banks often waive a first late or annual fee if you ask.",
                    listOf(QAnswer(KEEP, "I know about it"), QAnswer(EDIT, "Fix it")),
                ),
            )
        }

        // Money out with no shop named: the SMS can't say whether it was a spend or a transfer.
        recent.filter { it.kind in spendKinds && it.origin == "sms" && it.merchant.isNullOrBlank() }.forEach { e ->
            add(
                Question(
                    "kind:${e.id}", QuestionKind.SPEND_OR_TRANSFER, e.id,
                    "Was ${rupees(e.amountPaise)} on ${day(e.timeMillis)} a spend or a transfer?",
                    "The bank SMS names no shop" + (e.last4?.let { ", only that it left ••$it." } ?: "."),
                    listOf(
                        QAnswer(SPEND, "Spend"), QAnswer(TRANSFER, "Transfer"), QAnswer(CARD_BILL, "Card bill"),
                        QAnswer(LOAN_EMI, "Loan EMI"), QAnswer(INVESTED, "Investment"),
                    ),
                ),
            )
        }

        // UI2 (0.18.0): money left for a shop the bank named only in code (a UPI id or bank filler).
        // It still counts as spent; the question asks for a name, used for later spends there too.
        recent.filter { it.kind in spendKinds && it.origin != "manual" && !it.merchant.isNullOrBlank() }
            .filter { com.inbakumar.finance.core.names.ShopName.clean(it.merchant) == null }
            .distinctBy { it.merchant!!.trim().lowercase() }
            .forEach { e ->
                add(
                    Question(
                        "unknown:" + e.merchant!!.trim().lowercase(), QuestionKind.UNKNOWN_SHOP, e.id,
                        "Where was ${rupees(e.amountPaise)} spent on ${day(e.timeMillis)}?",
                        "The bank gave no shop name" + (e.last4?.let { ", only that it left ••$it" } ?: "") +
                            ". It still counts as spent. A name you give is used for later spends there too.",
                        listOf(QAnswer(EDIT, "Name the shop"), QAnswer(KEEP, "Leave it")),
                    ),
                )
            }

        // A shop filed under a different category from where it nearly always goes.
        recent.filter { it.kind in spendKinds && !it.merchant.isNullOrBlank() && !isEmpty(it.category) }.forEach { e ->
            val (cat, share) = usual[e.merchant!!.trim().lowercase()] ?: return@forEach
            if (share < 0.8 || cat.equals(e.category!!.trim(), ignoreCase = true)) return@forEach
            add(
                Question(
                    "unusual:${e.id}", QuestionKind.UNUSUAL_CATEGORY, e.id,
                    "${e.merchant.trim()} is usually $cat",
                    "This ${rupees(e.amountPaise)} on ${day(e.timeMillis)} is in ${e.category.trim()}.",
                    listOf(QAnswer(USE_USUAL, "Move to $cat"), QAnswer(KEEP, "Keep ${e.category.trim()}")),
                    usualCategory = cat,
                ),
            )
        }

        // A spend several times bigger than this category's usual one.
        recent.filter { it.kind in spendKinds && !isEmpty(it.category) }.forEach { e ->
            val median = typical[e.category!!.trim()] ?: return@forEach
            if (median <= 0 || e.amountPaise < BIG_MIN_PAISE || e.amountPaise < median * BIG_TIMES) return@forEach
            val times = (e.amountPaise / median).coerceAtLeast(BIG_TIMES.toLong())
            add(
                Question(
                    "big:${e.id}", QuestionKind.BIG_SPEND, e.id,
                    "Is ${rupees(e.amountPaise)}${at(e)} right?",
                    "It's about $times times your usual ${e.category.trim()} spend of ${rupees(median)}.",
                    listOf(QAnswer(KEEP, "It's right"), QAnswer(EXCEPTIONAL, "Right, a one-off"), QAnswer(EDIT, "Fix it")),
                ),
            )
        }

        // A shop seen for the first time, with no category yet: one question per shop.
        // #123: the name is cleaned first, so bank filler ("merchant site") never counts as a shop
        // and two spellings of one shop give one question.
        recent.filter { it.kind in spendKinds && !it.merchant.isNullOrBlank() && isEmpty(it.category) }
            .filter { com.inbakumar.finance.core.names.ShopName.clean(it.merchant) != null }
            .filter { usual[it.merchant!!.trim().lowercase()] == null }
            .distinctBy { shopKey(it.merchant!!) }
            .forEach { e ->
                val shop = com.inbakumar.finance.core.names.ShopName.clean(e.merchant)!!
                add(
                    Question(
                        "shop:" + shopKey(e.merchant!!), QuestionKind.SHOP_CATEGORY, e.id,
                        "Which category is $shop?",
                        "New shop: ${rupees(e.amountPaise)} on ${day(e.timeMillis)}. Your answer is used for its later spends too.",
                        // R9 (1.1.1): a well-known kind of shop gets its likely category first; a new phone with no
                        // history still gets the starter categories, never only "Other…".
                        (listOfNotNull(com.inbakumar.finance.core.suggest.KnownShops.categoryFor(shop)) + suggestions +
                            com.inbakumar.finance.core.suggest.KnownShops.STARTERS)
                            .distinctBy { it.lowercase() }.take(3).map { QAnswer(CATEGORY_PREFIX + it, it) } + QAnswer(PICK, "Other…"),
                        merchant = e.merchant!!.trim(),
                    ),
                )
            }

        // #124: a big credit with no readable name, most likely salary; one tap names it.
        recent.filter { it.kind == "INCOME" && it.amountPaise >= SALARY_MIN_PAISE && !isSalary(it) }
            .filter { com.inbakumar.finance.core.names.ShopName.clean(it.merchant) == null }
            .maxByOrNull { it.amountPaise }
            ?.let { e ->
                add(
                    Question(
                        "salary:${e.id}", QuestionKind.SALARY, e.id,
                        "Is ${rupees(e.amountPaise)} on ${day(e.timeMillis)} your salary?",
                        "The bank gave no name for it. Salary counts in your month even when it comes a few days early.",
                        listOf(QAnswer(SALARY, "Salary"), QAnswer(NOT_SALARY, "Other money in")),
                    ),
                )
            }

        return out.sortedBy { it.kind.ordinal }.take(limit)
    }

    /** Two charges of at least ₹50, this close together, at one shop, are asked about (C2). */
    const val DOUBLE_MIN_PAISE = 5_000L
    const val DOUBLE_WINDOW_MILLIS = 15L * 60_000L
    private val feeWords = Regex(
        """(?i)\b(late\s*(payment)?\s*fee|annual\s*fee|joining\s*fee|renewal\s*fee|penalty|finance\s*charges?|interest\s*charged|over\s*limit|overlimit|cash\s*advance\s*fee|surcharge|bounce\s*charges?|processing\s*fee|service\s*charges?|gst\s*on\s*fee)\b""",
    )

    /** A spend at least this many times its category's median, and at least ₹2,000, gets a question. */
    const val BIG_TIMES = 5
    const val BIG_MIN_PAISE = 200_000L

    /** Median of each group's amounts, for groups with at least [minCount] amounts. */
    fun medians(amounts: List<Pair<String, Long>>, minCount: Int = 5): Map<String, Long> =
        amounts.groupBy({ it.first.trim() }, { it.second }).filterValues { it.size >= minCount }.mapValues { (_, v) ->
            val s = v.sorted()
            if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2
        }

    /** Each shop's most used category and its share, for shops with at least [minUses] categorised spends. */
    fun usualCategories(rows: List<Triple<String, String, Int>>, minUses: Int = 3): Map<String, Pair<String, Double>> =
        rows.filter { !isEmpty(it.second) }.groupBy { it.first.trim().lowercase() }.mapNotNull { (shop, list) ->
            val total = list.sumOf { it.third }
            if (total < minUses) return@mapNotNull null
            val top = list.groupBy { it.second.trim() }.mapValues { (_, v) -> v.sumOf { it.third } }.maxBy { it.value }
            shop to (top.key to top.value.toDouble() / total)
        }.toMap()

    private fun isEmpty(category: String?) = category == null || category.trim().lowercase() in noCategory ||
        category.trim().lowercase().startsWith("misc")

    private fun at(e: QEntry) = e.merchant?.takeIf { it.isNotBlank() }?.let { " at ${it.trim()}" } ?: ""

    private fun rupees(paise: Long): String {
        val r = paise / 100
        val s = r.toString()
        if (s.length <= 3) return "₹$s"
        val last3 = s.takeLast(3)
        val rest = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
        return "₹$rest,$last3"
    }
}
