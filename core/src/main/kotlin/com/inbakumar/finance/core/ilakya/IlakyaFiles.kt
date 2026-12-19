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
 *  - aagaaru-email-inbox.json, written by Ilakya from Don's bank emails and read by Aagaaru.
 *    Each email is matched to the spend its SMS already added, or becomes its own entry.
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
private data class EmailInbox(val emails: List<EmailSpend> = emptyList())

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
        }
        return pretty.encodeToString(JsonObject.serializer(), obj)
    }

    /**
     * Reads Ilakya's email file. Emails with no id, an unreadable time or no amount are skipped;
     * a file that isn't this format reads as no emails.
     */
    fun parseEmails(text: String): List<EmailRecord> {
        val inbox = runCatching { json.decodeFromString(EmailInbox.serializer(), text) }.getOrNull() ?: return emptyList()
        return inbox.emails.mapNotNull { e ->
            val time = runCatching { OffsetDateTime.parse(e.time).toInstant().toEpochMilli() }.getOrNull() ?: return@mapNotNull null
            val paise = Math.round(e.amount * 100)
            if (e.id.isBlank() || paise <= 0) return@mapNotNull null
            EmailRecord(
                id = e.id.take(120),
                timeMillis = time,
                amountPaise = paise,
                last4 = e.cardLast4?.filter(Char::isDigit)?.takeLast(4)?.ifEmpty { null },
                bank = e.bank?.let(::safeName)?.take(40)?.ifEmpty { null },
                merchant = e.merchant?.let(::safeName)?.take(60)?.ifEmpty { null },
                items = e.items.map(::safeName).filter { it.isNotEmpty() }.take(10).map { it.take(60) },
                rewardPoints = e.rewardPoints?.takeIf { it > 0 },
            )
        }
    }

    /**
     * The spend this email describes: same amount, within 3 hours, and the same card when both
     * name one. The closest in time wins; null when none fits.
     */
    fun match(email: EmailRecord, candidates: List<MatchCandidate>): Long? =
        candidates.filter { c ->
            c.amountPaise == email.amountPaise &&
                abs(c.timeMillis - email.timeMillis) <= 3 * 3_600_000L &&
                (c.last4 == null || email.last4 == null || c.last4.endsWith(email.last4) || email.last4.endsWith(c.last4))
        }.minByOrNull { abs(it.timeMillis - email.timeMillis) }?.id

    /** What the email adds to a spend's note: items and reward points. */
    fun noteFor(email: EmailRecord): String? {
        val parts = buildList {
            if (email.items.isNotEmpty()) add("Items: " + email.items.joinToString(", "))
            email.rewardPoints?.let { add("Reward points: " + (if (it % 1.0 == 0.0) it.toLong().toString() else it.toString())) }
        }
        return if (parts.isEmpty()) null else "From email. " + parts.joinToString(". ")
    }
}
