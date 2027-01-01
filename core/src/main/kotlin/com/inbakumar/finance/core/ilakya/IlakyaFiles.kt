package com.inbakumar.finance.core.ilakya

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/*
 * The two files Aagaaru shares with Don's assistant Ilakya, in a folder Don picks (a Google Drive
 * folder, so Drive's own app does the upload and Aagaaru keeps no internet access):
 *
 *  - aagaaru-daily-summary.json, written by Aagaaru each day: totals, budgets, bills and
 *    subscriptions coming up, and bank reminders Aagaaru doesn't use (bill due, statement, reward
 *    points expiring, insurance renewal, refund pending). Never card or account numbers,
 *    balances or OTPs.
 *  - aagaaru-email-inbox.json, written by Don's daily email task (since 21 Dec 2026) and read by
 *    Aagaaru. Each email is matched to the spend its SMS already added, or becomes its own entry;
 *    refunds and bills in it are read too (0.10.0).
 *
 * docs/ILAKYA_FILES.md describes both for whoever sets up Ilakya's side.
 */

const val SUMMARY_FILE = "aagaaru-daily-summary.json"
const val EMAIL_FILE = "aagaaru-email-inbox.json"

data class SummaryCategory(val category: String, val spendPaise: Long)
data class SummaryBudget(val category: String, val budgetPaise: Long, val spentPaise: Long)
data class SummaryBill(val name: String, val amountPaise: Long?, val due: LocalDate)
data class SummarySubscription(val shop: String, val amountPaise: Long, val due: LocalDate, val priceUp: Boolean)
data class SummaryReminder(val kind: String, val bank: String?, val received: LocalDate)

data class DailySummary(
    val writtenAt: Instant,
    val monthName: String,
    val moneyInPaise: Long,
    val moneyOutPaise: Long,
    val spendCount: Int,
    val yesterdaySpendPaise: Long,
    val topCategories: List<SummaryCategory>,
    val budgets: List<SummaryBudget>,
    val billsDueSoon: List<SummaryBill>,
    val subscriptionsDueSoon: List<SummarySubscription>,
    val reminders: List<SummaryReminder>,
    /** P6 (1.2.0): what Aagaaru asks Don's AI today; null or empty sends no questions. */
    val ai: AiBridge.Questions? = null,
)

/** One bank email as Ilakya passes it on. Only [id], [time] and [amount] are required. */
@Serializable
data class EmailSpend(
    val id: String = "",
    /** When the payment happened, ISO 8601 with offset: "2026-12-12T09:30:00+05:30". */
    val time: String = "",
    /** Rupees, for example 735.0. */
    val amount: Double = 0.0,
    val cardLast4: String? = null,
    val bank: String? = null,
    val merchant: String? = null,
    val items: List<String> = emptyList(),
    val rewardPoints: Double? = null,
)

@Serializable
private data class EmailRefund(
    val id: String = "",
    val time: String = "",
    val amount: Double = 0.0,
    val merchant: String? = null,
)

@Serializable
private data class EmailBill(
    val id: String = "",
    val name: String = "",
    val bank: String? = null,
    val amount: Double? = null,
    /** "2026-12-25". */
    val due: String = "",
)

/** P2 (1.1): the day's gold rates the morning task writes, in rupees per gram. */
@Serializable
private data class EmailGoldRates(
    /** "2026-12-25". */
    val date: String = "",
    val source: String? = null,
    val perGram24k: Double? = null,
    val perGram22k: Double? = null,
    val perGram18k: Double? = null,
)

/** P16 (1.2.0): units bought, from a fund house's allotment mail or a broker's contract note. */
@Serializable
private data class EmailAllotment(
    val id: String = "",
    /** The fund's or stock's code, the same one its price comes under: an ISIN, scheme code or ticker. */
    val code: String = "",
    val name: String = "",
    /** "equity fund", "debt fund", "hybrid fund", "stock", "etf", "gold", "nps"; missing reads as an equity fund. */
    val kind: String? = null,
    val units: Double = 0.0,
    /** Rupees paid for these units. */
    val amount: Double = 0.0,
    /** "2026-12-25". */
    val date: String = "",
)

/** P16 (1.2.0): the day's price of one fund (its NAV) or stock (its close), in rupees per unit. */
@Serializable
private data class EmailPrice(
    val code: String = "",
    val name: String? = null,
    val price: Double = 0.0,
    /** "2026-12-25". */
    val date: String = "",
)

@Serializable
private data class EmailAiCategory(val shop: String = "", val category: String = "", val sure: Boolean = false)

@Serializable
private data class EmailAiName(val shop: String = "", val name: String = "", val sure: Boolean = false)

@Serializable
private data class EmailAiPair(val pair: Long = 0, val same: Boolean = false, val sure: Boolean = false)

/** P6 (1.2.0): the AI's answers to the questions in the daily summary. */
@Serializable
private data class EmailAi(
    val categories: List<EmailAiCategory> = emptyList(),
    val shopNames: List<EmailAiName> = emptyList(),
    val duplicates: List<EmailAiPair> = emptyList(),
)

@Serializable
private data class EmailInbox(
    val emails: List<EmailSpend> = emptyList(),
    val refunds: List<EmailRefund> = emptyList(),
    val bills: List<EmailBill> = emptyList(),
    val goldRates: EmailGoldRates? = null,
    val allotments: List<EmailAllotment> = emptyList(),
    val prices: List<EmailPrice> = emptyList(),
    val ai: EmailAi? = null,
)

/** A refund the email feed found (N17). */
data class RefundRecord(val id: String, val timeMillis: Long, val amountPaise: Long, val merchant: String?)

/** A bill the email feed found (N17): its name, amount if given, and due date. */
data class BillRecord(val id: String, val name: String, val amountPaise: Long?, val due: java.time.LocalDate)

/** Everything usable in the email file, and how many entries were left out by the checks (N19, E15). */
data class EmailFile(
    val emails: List<EmailRecord>,
    val refunds: List<RefundRecord>,
    val bills: List<BillRecord>,
    val skipped: Int,
    /** P2 (1.1): the day's gold rates, when the file has a sensible set. */
    val goldRates: com.inbakumar.finance.core.wealth.GoldRates? = null,
    /** P16 (1.2.0): units bought, and the day's prices. */
    val allotments: List<com.inbakumar.finance.core.wealth.Allotment> = emptyList(),
    val prices: List<com.inbakumar.finance.core.wealth.Price> = emptyList(),
    /** P6 (1.2.0): the AI's answers, before Aagaaru checks them against its open questions. */
    val ai: AiBridge.Answers? = null,
)

/** An email ready to use: checked, with digits masked and only the last 4 of the card kept. */
data class EmailRecord(
    val id: String,
    val timeMillis: Long,
    val amountPaise: Long,
    val last4: String?,
    val bank: String?,
    val merchant: String?,
    val items: List<String>,
    val rewardPoints: Double?,
)

/** A spend already in Aagaaru that an email may describe. */
data class MatchCandidate(val id: Long, val timeMillis: Long, val amountPaise: Long, val last4: String?)

object IlakyaFiles {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val pretty = Json { prettyPrint = true }

    /** Digit runs of 3 or more are dropped from names, so no card or account number leaves the app. */
    fun safeName(raw: String): String = raw.replace(Regex("""[xX*•]*\d{3,}"""), "").replace(Regex("""\s+"""), " ").trim()

    private fun rupees(paise: Long): JsonPrimitive = JsonPrimitive(paise / 100.0)

    fun summaryJson(s: DailySummary, zone: ZoneId): String {
        val obj: JsonObject = buildJsonObject {
            put("from", "Aagaaru")
            put("version", 1)
            put("writtenAt", DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(s.writtenAt.atZone(zone)))
            put("note", "Amounts in rupees. No card numbers, account numbers, balances or OTPs.")
            put("month", buildJsonObject {
                put("name", s.monthName)
                put("moneyIn", rupees(s.moneyInPaise))
                put("moneyOut", rupees(s.moneyOutPaise))
                put("spendCount", s.spendCount)
            })
            put("yesterdaySpend", rupees(s.yesterdaySpendPaise))
            put("topCategories", buildJsonArray {
                s.topCategories.forEach { c ->
                    add(buildJsonObject { put("category", safeName(c.category)); put("spend", rupees(c.spendPaise)) })
                }
            })
            put("budgets", buildJsonArray {
                s.budgets.forEach { b ->
                    add(buildJsonObject {
                        put("category", safeName(b.category)); put("budget", rupees(b.budgetPaise)); put("spent", rupees(b.spentPaise))
                    })
                }
            })
            put("billsDueNext7Days", buildJsonArray {
                s.billsDueSoon.forEach { b ->
                    add(buildJsonObject {
                        put("name", safeName(b.name))
                        b.amountPaise?.let { put("amount", rupees(it)) }
                        put("due", b.due.toString())
                    })
                }
            })
            put("subscriptionsDueNext7Days", buildJsonArray {
                s.subscriptionsDueSoon.forEach { x ->
                    add(buildJsonObject {
                        put("shop", safeName(x.shop)); put("amount", rupees(x.amountPaise)); put("due", x.due.toString())
                        put("priceUp", x.priceUp)
                    })
                }
            })
            put("bankReminders", JsonArray(s.reminders.map { r ->
                buildJsonObject {
                    put("kind", r.kind)
                    r.bank?.let { put("bank", it) }
                    put("received", r.received.toString())
                }
            }))
            // P6 (1.2.0): questions for Don's AI. Answers go back in the email file under "ai", each with
            // "sure": true only when the AI is sure; anything else stays with Don.
            s.ai?.takeIf { !it.isEmpty }?.let { q ->
                put("aiQuestions", buildJsonObject {
                    put("categoriesAllowed", JsonArray(q.categories.map { JsonPrimitive(safeName(it)) }))
                    put("shopsWithoutCategory", JsonArray(q.shops.take(AiBridge.MAX_QUESTIONS).map { x ->
                        buildJsonObject { put("shop", x.key); put("name", safeName(x.name)); put("spends", x.spends) }
                    }))
                    put("shopsWithoutName", JsonArray(q.names.take(AiBridge.MAX_QUESTIONS).map { x ->
                        buildJsonObject { put("shop", x.key); put("bankWords", safeName(x.raw)) }
                    }))
                    put("maybeSameSpend", JsonArray(q.pairs.take(AiBridge.MAX_QUESTIONS).map { x ->
                        buildJsonObject { put("pair", x.id); put("first", safeName(x.first)); put("second", safeName(x.second)) }
                    }))
                })
            }
        }
        return pretty.encodeToString(JsonObject.serializer(), obj)
    }

    /** Largest single entry the feed may hold: ₹10 lakh. A bigger figure is almost surely misread. */
    const val MAX_ENTRY_PAISE = 100_000_000L
    /** Entries older than this, or more than a day ahead, are left out (audit E15). */
    const val MAX_AGE_MILLIS = 60L * 86_400_000L
    const val MAX_ENTRIES = 2_000
    /** A gram of gold outside ₹1,000 to ₹10 lakh is surely misread. */
    const val GOLD_MIN_PAISE = 100_000L
    const val GOLD_MAX_PAISE = 100_000_000L

    /**
     * Reads the email file. Entries with no id, an unreadable time, no amount, an amount over
     * [MAX_ENTRY_PAISE], a time older than [MAX_AGE_MILLIS] or more than a day ahead, or an id
     * already used in the file are left out and counted in [EmailFile.skipped]. A file that isn't
     * this format reads as empty.
     */
    fun parseInbox(text: String, nowMillis: Long = System.currentTimeMillis()): EmailFile {
        val inbox = runCatching { json.decodeFromString(EmailInbox.serializer(), text) }.getOrNull()
            ?: return EmailFile(emptyList(), emptyList(), emptyList(), 0)
        val gold = inbox.goldRates?.let { g ->
            val day = runCatching { java.time.LocalDate.parse(g.date) }.getOrNull()
            fun perGram(v: Double?): Long? = v?.let { Math.round(it * 100) }?.takeIf { it in GOLD_MIN_PAISE..GOLD_MAX_PAISE }
            val k24 = perGram(g.perGram24k)
            if (day == null || k24 == null) null
            else com.inbakumar.finance.core.wealth.GoldRates(
                day.toEpochDay(), k24, perGram(g.perGram22k), perGram(g.perGram18k), g.source?.let(::safeName)?.take(60)?.ifEmpty { null },
            )
        }
        var skipped = 0
        val ids = HashSet<String>()
        fun timeOk(t: Long) = t in (nowMillis - MAX_AGE_MILLIS)..(nowMillis + 86_400_000L)
        fun idOk(id: String) = id.isNotBlank() && ids.add(id.take(120))
        val emails = inbox.emails.take(MAX_ENTRIES).mapNotNull { e ->
            val time = runCatching { OffsetDateTime.parse(e.time).toInstant().toEpochMilli() }.getOrNull()
            val paise = Math.round(e.amount * 100)
            if (time == null || !timeOk(time) || paise <= 0 || paise > MAX_ENTRY_PAISE || !idOk(e.id)) { skipped++; return@mapNotNull null }
            EmailRecord(
                id = e.id.take(120),
                timeMillis = time,
                amountPaise = paise,
                last4 = e.cardLast4?.filter(Char::isDigit)?.takeLast(4)?.ifEmpty { null },
                bank = e.bank?.let(::safeName)?.take(40)?.ifEmpty { null },
                merchant = e.merchant?.let(::safeName)?.take(60)?.ifEmpty { null },
                items = e.items.map(::safeName).filter { it.isNotEmpty() }.take(10).map { it.take(60) },
                rewardPoints = e.rewardPoints?.takeIf { it > 0 && it < 1_000_000 },
            )
        }
        val refunds = inbox.refunds.take(MAX_ENTRIES).mapNotNull { r ->
            val time = runCatching { OffsetDateTime.parse(r.time).toInstant().toEpochMilli() }.getOrNull()
            val paise = Math.round(r.amount * 100)
            if (time == null || !timeOk(time) || paise <= 0 || paise > MAX_ENTRY_PAISE || !idOk(r.id)) { skipped++; return@mapNotNull null }
            RefundRecord(r.id.take(120), time, paise, r.merchant?.let(::safeName)?.take(60)?.ifEmpty { null })
        }
        val bills = inbox.bills.take(MAX_ENTRIES).mapNotNull { b ->
            val due = runCatching { java.time.LocalDate.parse(b.due) }.getOrNull()
            val name = listOfNotNull(b.bank?.let(::safeName), safeName(b.name)).filter { it.isNotEmpty() }.joinToString(" ").take(60)
            val paise = b.amount?.let { Math.round(it * 100) }?.takeIf { it in 1..MAX_ENTRY_PAISE }
            if (due == null || name.isEmpty() || !idOk(b.id)) { skipped++; return@mapNotNull null }
            BillRecord(b.id.take(120), name, paise, due)
        }
        val allotments = inbox.allotments.take(MAX_ENTRIES).mapNotNull { a ->
            val day = runCatching { java.time.LocalDate.parse(a.date) }.getOrNull()
            val paise = Math.round(a.amount * 100)
            val code = a.code.trim().take(30)
            if (day == null || code.isEmpty() || a.units <= 0 || a.units > 10_000_000 || paise <= 0 || paise > MAX_ENTRY_PAISE || !idOk(a.id)) {
                skipped++; return@mapNotNull null
            }
            com.inbakumar.finance.core.wealth.Allotment(
                a.id.take(120), code, safeName(a.name).take(60).ifEmpty { code }, kindOf(a.kind), a.units, paise, day.toEpochDay(),
            )
        }
        val prices = inbox.prices.take(MAX_ENTRIES).mapNotNull { p ->
            val day = runCatching { java.time.LocalDate.parse(p.date) }.getOrNull()
            val paise = Math.round(p.price * 100)
            val code = p.code.trim().take(30)
            if (day == null || code.isEmpty() || paise <= 0 || paise > MAX_ENTRY_PAISE) { skipped++; return@mapNotNull null }
            com.inbakumar.finance.core.wealth.Price(
                com.inbakumar.finance.core.wealth.Investments.codeKey(code), paise, day.toEpochDay(), p.name?.let(::safeName)?.take(60)?.ifEmpty { null },
            )
        }
        val ai = inbox.ai?.let { x ->
            AiBridge.Answers(
                categories = x.categories.take(AiBridge.MAX_QUESTIONS * 2).map { AiBridge.CategoryAnswer(it.shop.take(80), it.category.take(40), it.sure) },
                names = x.shopNames.take(AiBridge.MAX_QUESTIONS * 2).map { AiBridge.NameAnswer(it.shop.take(80), it.name.take(60), it.sure) },
                pairs = x.duplicates.take(AiBridge.MAX_QUESTIONS * 2).map { AiBridge.PairAnswer(it.pair, it.same, it.sure) },
            )
        }
        return EmailFile(emails, refunds, bills, skipped, gold, allotments, prices, ai)
    }

    private fun kindOf(text: String?): com.inbakumar.finance.core.wealth.HoldingKind? {
        val t = text?.lowercase()?.trim() ?: return null
        return when {
            "debt" in t || "liquid" in t -> com.inbakumar.finance.core.wealth.HoldingKind.DEBT_FUND
            "hybrid" in t || "balanced" in t -> com.inbakumar.finance.core.wealth.HoldingKind.HYBRID_FUND
            "etf" in t -> com.inbakumar.finance.core.wealth.HoldingKind.ETF
            "gold" in t -> com.inbakumar.finance.core.wealth.HoldingKind.GOLD_FUND
            "nps" in t -> com.inbakumar.finance.core.wealth.HoldingKind.NPS
            "stock" in t || "share" in t || "equity share" in t -> com.inbakumar.finance.core.wealth.HoldingKind.STOCK
            "fund" in t || "equity" in t -> com.inbakumar.finance.core.wealth.HoldingKind.EQUITY_FUND
            else -> null
        }
    }

    /** The spends in the email file, as [parseInbox] reads them. */
    fun parseEmails(text: String, nowMillis: Long = System.currentTimeMillis()): List<EmailRecord> = parseInbox(text, nowMillis).emails

    /** How an email's payment matched the spends Aagaaru already has (second audit Y9). */
    sealed interface EmailMatch {
        data class One(val id: Long) : EmailMatch
        /** Two or more spends could be it, and nothing tells them apart. */
        data class Several(val count: Int) : EmailMatch
        object None : EmailMatch
    }

    /**
     * The spend this email describes: same amount, within 3 hours, and the same card when both
     * name one. When the card is missing on either side, it matches only if it is the one spend
     * that fits; two or more that fit attach to neither (second audit Y9).
     */
    fun matchOutcome(email: EmailRecord, candidates: List<MatchCandidate>): EmailMatch {
        val fits = candidates.filter { c ->
            c.amountPaise == email.amountPaise &&
                abs(c.timeMillis - email.timeMillis) <= 3 * 3_600_000L &&
                (c.last4 == null || email.last4 == null || sameCard(c.last4, email.last4))
        }
        if (fits.isEmpty()) return EmailMatch.None
        val sameCard = fits.filter { it.last4 != null && email.last4 != null && sameCard(it.last4, email.last4) }
        return when {
            sameCard.size == 1 -> EmailMatch.One(sameCard[0].id)
            sameCard.size > 1 -> EmailMatch.Several(sameCard.size)
            fits.size == 1 -> EmailMatch.One(fits[0].id)
            else -> EmailMatch.Several(fits.size)
        }
    }

    private fun sameCard(a: String, b: String) = a.endsWith(b) || b.endsWith(a)

    /** The one spend this email describes, or null when none or several fit. */
    fun match(email: EmailRecord, candidates: List<MatchCandidate>): Long? =
        (matchOutcome(email, candidates) as? EmailMatch.One)?.id

    /** What the email adds to a spend's note: items and reward points. */
    fun noteFor(email: EmailRecord): String? {
        val parts = buildList {
            if (email.items.isNotEmpty()) add("Items: " + email.items.joinToString(", "))
            email.rewardPoints?.let { add("Reward points: " + (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString())) }
        }
        return if (parts.isEmpty()) null else "From email. " + parts.joinToString(". ")
    }
}
