package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.model.Money
import java.time.YearMonth

/** 1.4.0: one spend or payment as the reports below need it. */
data class Row(
    val month: YearMonth,
    val amountPaise: Long,
    val merchant: String?,
    val category: String?,
    val note: String?,
    val rawType: String?,
    val accountLast4: String?,
    val onCard: Boolean,
    val hasRef: Boolean,
)

/** G18: how a spend was paid, worked out from what the SMS or file said; Don types nothing. */
enum class PaymentMode(val label: String) { UPI("UPI"), CARD("Card"), CASH("Cash"), BANK("Bank transfer"), AUTO("Auto-debit"), WALLET("Wallet"), OTHER("Other") }

object PaymentModes {
    fun of(r: Row): PaymentMode {
        val t = listOfNotNull(r.merchant, r.note, r.rawType).joinToString(" ").lowercase()
        return when {
            Regex("""\b(nach|ecs|mandate|autopay|auto debit|standing instruction|\bsi\b|e-mandate)""").containsMatchIn(t) -> PaymentMode.AUTO
            r.rawType?.startsWith("WALLET") == true || "wallet" in t -> PaymentMode.WALLET
            r.onCard || "card" in t -> PaymentMode.CARD
            Regex("""\b(upi|vpa|@ok|@ybl|@paytm|@axl|@ibl)""").containsMatchIn(t) || r.rawType == "SCREENSHOT" -> PaymentMode.UPI
            Regex("""\b(neft|imps|rtgs)\b""").containsMatchIn(t) -> PaymentMode.BANK
            r.rawType == "MANUAL" && r.accountLast4 == null -> PaymentMode.CASH
            r.hasRef && r.accountLast4 != null -> PaymentMode.UPI
            else -> PaymentMode.OTHER
        }
    }

    fun split(rows: List<Row>): List<Pair<PaymentMode, Long>> =
        rows.groupBy { of(it) }.mapValues { (_, v) -> v.sumOf { it.amountPaise } }.entries.sortedByDescending { it.value }.map { it.key to it.value }
}

/** G20: how groceries are bought, so quick-delivery top-ups can be seen against the planned shop. */
object BuyingPattern {
    enum class Kind(val label: String) { BULK("Monthly bulk"), FRESH("Weekly fresh"), QUICK("Quick delivery") }

    private val quick = listOf("blinkit", "zepto", "instamart", "bb now", "bbnow", "swiggy instamart", "flipkart minutes", "jiomart express", "dunzo")
    private val bulk = listOf("dmart", "d mart", "avenue supermarts", "bigbasket", "big basket", "reliance smart", "spencer", "more retail", "star bazaar", "metro cash")

    fun of(r: Row, typicalPaise: Long): Kind {
        val m = r.merchant.orEmpty().lowercase()
        return when {
            quick.any { it in m } -> Kind.QUICK
            bulk.any { it in m } || r.amountPaise >= typicalPaise * 3 -> Kind.BULK
            else -> Kind.FRESH
        }
    }

    /** Grocery rows only; the typical spend is their median. */
    fun split(groceries: List<Row>): List<Pair<Kind, Long>> {
        if (groceries.isEmpty()) return emptyList()
        val sorted = groceries.map { it.amountPaise }.sorted()
        val median = sorted[sorted.size / 2]
        return groceries.groupBy { of(it, median) }.mapValues { (_, v) -> v.sumOf { it.amountPaise } }.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }
}

/** G1: an account with far fewer entries in a month than its usual, a sign that SMS went missing. */
object MonthGaps {
    data class Gap(val accountLast4: String, val month: YearMonth, val entries: Int, val usual: Int)

    fun find(rows: List<Row>, thisMonth: YearMonth): List<Gap> {
        val out = ArrayList<Gap>()
        rows.filter { it.accountLast4 != null }.groupBy { it.accountLast4!! }.forEach { (acct, list) ->
            val perMonth = list.groupingBy { it.month }.eachCount()
            for (k in 1..3) {
                val m = thisMonth.minusMonths(k.toLong())
                val before = (1..6).map { perMonth[m.minusMonths(it.toLong())] ?: 0 }.filter { it > 0 }
                if (before.size < 3) continue
                val usual = before.sorted()[before.size / 2]
                val n = perMonth[m] ?: 0
                if (usual >= 6 && n * 2 < usual) out += Gap(acct, m, n, usual)
            }
        }
        return out.sortedByDescending { it.month }
    }
}

/** C12: the few shops that take most of the money. */
object Pareto {
    data class Shop(val name: String, val paise: Long, val cumulativePercent: Int)

    fun of(rows: List<Row>): List<Shop> {
        val total = rows.sumOf { it.amountPaise }.takeIf { it > 0 } ?: return emptyList()
        var run = 0L
        return rows.filter { !it.merchant.isNullOrBlank() }.groupBy { it.merchant!!.trim().lowercase() }
            .map { (_, v) -> v.first().merchant!!.trim() to v.sumOf { it.amountPaise } }
            .sortedByDescending { it.second }.take(12)
            .map { (n, p) -> run += p; Shop(n, p, (run * 100 / total).toInt()) }
    }
}

/** C9: where this month's money in went, step by step. */
object Waterfall {
    data class Step(val label: String, val paise: Long)

    fun of(moneyInPaise: Long, spendByGroup: List<Pair<String, Long>>, committedPaise: Long, investedPaise: Long): List<Step> {
        val steps = ArrayList<Step>()
        steps += Step("Money in", moneyInPaise)
        spendByGroup.sortedByDescending { it.second }.take(5).forEach { steps += Step(it.first, -it.second) }
        val rest = spendByGroup.sortedByDescending { it.second }.drop(5).sumOf { it.second }
        if (rest > 0) steps += Step("Other spending", -rest)
        if (committedPaise > 0) steps += Step("Loans", -committedPaise)
        if (investedPaise > 0) steps += Step("Invested", -investedPaise)
        steps += Step("Left over", moneyInPaise - spendByGroup.sumOf { it.second } - committedPaise - investedPaise)
        return steps
    }
}

/** Drawdown: how far a value has fallen from its highest point, for the investments chart. */
object Drawdown {
    fun of(values: List<Long>): List<Int> {
        var peak = Long.MIN_VALUE
        return values.map { v -> peak = maxOf(peak, v); if (peak <= 0) 0 else ((v - peak) * 100 / peak).toInt() }
    }
}

/** G5: what went wrong this month and the fix, by fixed rules: cut a category, switch card, stop a subscription. */
object MonthReview {
    data class Point(val what: String, val fix: String, val paise: Long)

    fun of(
        thisMonth: Map<String, Long>,
        usualMonth: Map<String, Long>,
        daysGone: Int,
        daysInMonth: Int,
        missedRewardsPaise: Long?,
        missedRewardsTip: String?,
        subscriptionsUpPaise: Long,
    ): List<Point> {
        val out = ArrayList<Point>()
        val pace = if (daysGone in 1 until daysInMonth) daysInMonth.toDouble() / daysGone else 1.0
        thisMonth.forEach { (cat, p) ->
            val usual = usualMonth[cat] ?: return@forEach
            if (usual < 1_000_00) return@forEach
            val heading = (p * pace).toLong()
            if (heading > usual * 5 / 4) {
                val over = heading - usual
                out += Point(
                    if (pace > 1.0) "$cat is heading for ${Money.format(heading)}, against a usual ${Money.format(usual)}" else "$cat came to ${Money.format(p)}, against a usual ${Money.format(usual)}",
                    "Hold $cat to ${Money.format(usual)} next month; that keeps ${Money.format(over)}.",
                    over,
                )
            }
        }
        missedRewardsPaise?.takeIf { it >= 100_00 }?.let {
            out += Point("Rewards missed by paying with another card: ${Money.format(it)}", missedRewardsTip ?: "Check Which card where before paying.", it)
        }
        if (subscriptionsUpPaise > 0) out += Point("Subscriptions cost ${Money.format(subscriptionsUpPaise)} more than before", "Stop the one you use least.", subscriptionsUpPaise)
        return out.sortedByDescending { it.paise }.take(5)
    }
}
