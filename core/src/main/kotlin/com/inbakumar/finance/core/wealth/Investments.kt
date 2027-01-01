package com.inbakumar.finance.core.wealth

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** P19 (1.2.0): whose an asset, holding or account is. */
@Serializable
enum class Owner(val label: String) { YOU("You"), PARTNER("Partner"), JOINT("Joint") }

/** P19 (1.2.0): the classes the allocation bar is drawn in. Property stays out of the bar. */
@Serializable
enum class AssetClass(val label: String) { EQUITY("Equity"), DEBT("Debt"), GOLD("Gold"), CASH("Cash"), PROPERTY("Property"), OTHER("Other") }

/** P16 (1.2.0): kinds of investment. [priced] ones follow the morning file's price; the rest keep a typed value. */
@Serializable
enum class HoldingKind(val label: String, val assetClass: AssetClass, val priced: Boolean) {
    EQUITY_FUND("Equity fund", AssetClass.EQUITY, true),
    DEBT_FUND("Debt fund", AssetClass.DEBT, true),
    HYBRID_FUND("Hybrid fund", AssetClass.EQUITY, true),
    STOCK("Stock", AssetClass.EQUITY, true),
    ETF("ETF", AssetClass.EQUITY, true),
    GOLD_FUND("Gold fund or bond", AssetClass.GOLD, true),
    NPS("NPS", AssetClass.EQUITY, true),
    PPF("PPF", AssetClass.DEBT, false),
    EPF("EPF", AssetClass.DEBT, false),
    OTHER("Other", AssetClass.OTHER, false),
}

/**
 * P16 (1.2.0): one fund, stock or scheme. Units and cost grow from the morning file's allotments; Don
 * types a holding only once, or never when the file brings it. [code] matches the file's prices.
 */
@Serializable
data class Holding(
    val id: String,
    val name: String,
    val kind: HoldingKind,
    val code: String? = null,
    val units: Double = 0.0,
    val costPaise: Long = 0,
    val owner: Owner = Owner.YOU,
    /** For a holding with no daily price (PPF, EPF, other): the value Don typed, and when. */
    val valuePaise: Long? = null,
    val asOfEpochDay: Long = 0,
    /** P20: the stock plan's lines, per unit. */
    val buyBelowPaise: Long? = null,
    val pauseAbovePaise: Long? = null,
    /** P20: the stock's share of all stocks that Don aims for, in percent. */
    val targetPercent: Int? = null,
    /** Allotments already added, so one is never counted twice. */
    val allotmentIds: List<String> = emptyList(),
)

/** P16 (1.2.0): a day's price for one [code], from the morning file. */
@Serializable
data class Price(val code: String, val pricePaise: Long, val epochDay: Long, val name: String? = null)

/** P16 (1.2.0): units bought, from an allotment mail or contract note, as the morning file passes it. */
data class Allotment(
    val id: String,
    val code: String,
    val name: String,
    val kind: HoldingKind?,
    val units: Double,
    val amountPaise: Long,
    val epochDay: Long,
)

/** P19 (1.2.0): the mix Don aims for, in percent of equity, debt, gold and cash. */
@Serializable
data class Targets(val equity: Int, val debt: Int, val gold: Int, val cash: Int) {
    val valid: Boolean get() = listOf(equity, debt, gold, cash).all { it in 0..100 } && equity + debt + gold + cash == 100
    fun percent(c: AssetClass): Int? = when (c) {
        AssetClass.EQUITY -> equity; AssetClass.DEBT -> debt; AssetClass.GOLD -> gold; AssetClass.CASH -> cash
        else -> null
    }
}

/** P20 (1.2.0): where a stock's price sits against Don's lines. */
@Serializable
enum class Zone(val label: String) { BUY("In the buy zone"), HOLD("Between your lines"), PAUSE("Above your pause line") }

/** P16 (1.2.0): a monthly investment seen in bank SMS, when it is next due, and whether this month's is missing. */
data class Sip(val name: String, val day: Int, val amountPaise: Long, val lastEpochDay: Long, val nextEpochDay: Long, val missed: Boolean)

object Investments {
    /** A price older than this many days is shown with its date, never taken as today's. */
    const val STALE_DAYS = 3

    fun codeKey(code: String): String = code.trim().uppercase().replace(Regex("""\s+"""), "")

    fun priceFor(h: Holding, prices: Map<String, Price>): Price? =
        if (!h.kind.priced) null else h.code?.let { prices[codeKey(it)] }

    /** Units × the newest price; for a holding with no price, its typed value, else what was paid. */
    fun value(h: Holding, prices: Map<String, Price>): Long {
        val p = priceFor(h, prices)
        if (p != null && h.units > 0) return Math.round(h.units * p.pricePaise)
        return h.valuePaise ?: h.costPaise
    }

    fun totalValue(holdings: List<Holding>, prices: Map<String, Price>): Long = holdings.sumOf { value(it, prices) }
    fun totalCost(holdings: List<Holding>): Long = holdings.sumOf { it.costPaise }

    /**
     * Adds each allotment not seen before to the holding with its code, or starts a new holding for it.
     * An allotment's id is remembered on the holding, so a file read twice adds nothing twice.
     */
    fun mergeAllotments(holdings: List<Holding>, allotments: List<Allotment>, idFor: () -> String): List<Holding> {
        val seen = holdings.flatMap { it.allotmentIds }.toMutableSet()
        val out = holdings.toMutableList()
        for (a in allotments.sortedBy { it.epochDay }) {
            if (a.id in seen || a.units <= 0) continue
            seen += a.id
            val key = codeKey(a.code)
            val i = out.indexOfFirst { it.code?.let(::codeKey) == key }
            if (i >= 0) {
                val h = out[i]
                out[i] = h.copy(units = h.units + a.units, costPaise = h.costPaise + a.amountPaise, allotmentIds = (h.allotmentIds + a.id).takeLast(MAX_IDS))
            } else {
                out += Holding(
                    id = idFor(), name = a.name, kind = a.kind ?: HoldingKind.EQUITY_FUND, code = a.code.trim(),
                    units = a.units, costPaise = a.amountPaise, asOfEpochDay = a.epochDay, allotmentIds = listOf(a.id),
                )
            }
        }
        return out
    }

    private const val MAX_IDS = 400

    /** P20: the zone for a stock with lines and a price; null when it has neither. */
    fun zone(h: Holding, price: Price?): Zone? {
        val p = price?.pricePaise ?: return null
        if (h.buyBelowPaise == null && h.pauseAbovePaise == null) return null
        return when {
            h.buyBelowPaise != null && p <= h.buyBelowPaise -> Zone.BUY
            h.pauseAbovePaise != null && p >= h.pauseAbovePaise -> Zone.PAUSE
            else -> Zone.HOLD
        }
    }

    /** P20: stocks whose share of all stocks is at least 5 points above Don's target for them. */
    fun overweight(holdings: List<Holding>, prices: Map<String, Price>): Set<String> {
        val stocks = holdings.filter { it.kind == HoldingKind.STOCK }
        val total = stocks.sumOf { value(it, prices) }
        if (total <= 0) return emptySet()
        return stocks.filter { h -> h.targetPercent != null && value(h, prices) * 100 / total >= h.targetPercent + 5 }.map { it.id }.toSet()
    }

    /**
     * P20: stocks whose zone changed since [before] (holding id to zone), for the one alert a day. A stock
     * seen for the first time doesn't count as a change.
     */
    fun zoneChanges(before: Map<String, Zone>, now: Map<String, Zone>): List<Pair<String, Zone>> =
        now.filter { (id, z) -> before[id] != null && before[id] != z && z != Zone.HOLD }.toList()

    /** One investment debit: its name (the shop or fund house), amount and day. */
    data class Debit(val name: String, val amountPaise: Long, val epochDay: Long)

    /**
     * P16: monthly investments found in bank SMS: a name debited in at least 2 of the last 4 months, on days
     * within 5 of each other. It is missed when its usual day plus 3 has passed this month with no debit.
     */
    fun sips(debits: List<Debit>, today: LocalDate): List<Sip> {
        val from = today.withDayOfMonth(1).minusMonths(4).toEpochDay()
        return debits.filter { it.epochDay >= from && it.amountPaise > 0 }
            .groupBy { nameKey(it.name) }
            .filterKeys { it.isNotEmpty() }
            .mapNotNull { (_, list) ->
                val byMonth = list.groupBy { LocalDate.ofEpochDay(it.epochDay).withDayOfMonth(1) }
                if (byMonth.size < 2) return@mapNotNull null
                val days = byMonth.values.map { LocalDate.ofEpochDay(it.minOf { d -> d.epochDay }).dayOfMonth }.sorted()
                if (days.last() - days.first() > 5) return@mapNotNull null
                val day = days[days.size / 2]
                val last = list.maxBy { it.epochDay }
                val thisMonth = today.withDayOfMonth(1)
                val paidThisMonth = byMonth.keys.any { it == thisMonth }
                val dueThisMonth = thisMonth.withDayOfMonth(minOf(day, thisMonth.lengthOfMonth()))
                val next = if (paidThisMonth || today.isAfter(dueThisMonth.plusDays(3))) {
                    val m = thisMonth.plusMonths(1)
                    m.withDayOfMonth(minOf(day, m.lengthOfMonth()))
                } else dueThisMonth
                val missed = !paidThisMonth && today.isAfter(dueThisMonth.plusDays(3))
                Sip(last.name.trim(), day, last.amountPaise, last.epochDay, next.toEpochDay(), missed)
            }
            .sortedBy { it.nextEpochDay }
    }

    private fun nameKey(name: String): String = name.lowercase().filter { it.isLetter() }.take(20)

    /** The newest price per code: a later day replaces an earlier one, an older day never does. */
    fun keepPrices(old: Map<String, Price>, new: List<Price>): Map<String, Price> {
        val out = old.toMutableMap()
        new.forEach { p -> val k = codeKey(p.code); if ((out[k]?.epochDay ?: Long.MIN_VALUE) <= p.epochDay) out[k] = p.copy(code = k) }
        return out
    }

    /** One day's total: what the investments were worth and what was paid for them. */
    @Serializable
    data class Day(val epochDay: Long, val valuePaise: Long, val costPaise: Long)

    /** Keeps today's figure, one per day, for the last [keep] days. */
    fun recordDay(days: List<Day>, today: Long, valuePaise: Long, costPaise: Long, keep: Int = 400): List<Day> =
        (days.filterNot { it.epochDay == today } + Day(today, valuePaise, costPaise)).filter { it.epochDay > today - keep }.sortedBy { it.epochDay }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    fun pricesFromJson(text: String?): Map<String, Price> = text?.let { runCatching { json.decodeFromString<Map<String, Price>>(it) }.getOrNull() } ?: emptyMap()
    fun pricesToJson(p: Map<String, Price>): String = json.encodeToString(p)
    fun daysFromJson(text: String?): List<Day> = text?.let { runCatching { json.decodeFromString<List<Day>>(it) }.getOrNull() } ?: emptyList()
    fun daysToJson(d: List<Day>): String = json.encodeToString(d)
    fun zonesFromJson(text: String?): Map<String, Zone> = text?.let { runCatching { json.decodeFromString<Map<String, Zone>>(it) }.getOrNull() } ?: emptyMap()
    fun zonesToJson(z: Map<String, Zone>): String = json.encodeToString(z)
}

/** P19 (1.2.0): what Don's money is in, and whose it is. */
object Allocation {
    fun classOf(kind: AssetKind): AssetClass = when (kind) {
        AssetKind.GOLD -> AssetClass.GOLD
        AssetKind.DEPOSIT, AssetKind.PF -> AssetClass.DEBT
        AssetKind.INVESTMENT -> AssetClass.EQUITY
        AssetKind.PROPERTY -> AssetClass.PROPERTY
        AssetKind.CASH -> AssetClass.CASH
        AssetKind.OTHER -> AssetClass.OTHER
    }

    /** Value by class: bank balances count as cash, typed assets by kind, holdings by theirs. */
    fun byClass(bankPaise: Long, wealth: Wealth, prices: Map<String, Price>, gold: GoldRates?): Map<AssetClass, Long> {
        val out = HashMap<AssetClass, Long>()
        fun add(c: AssetClass, v: Long) { if (v != 0L) out[c] = (out[c] ?: 0L) + v }
        add(AssetClass.CASH, bankPaise)
        wealth.assets.forEach { add(classOf(it.kind), GoldValue.of(it, gold)) }
        wealth.holdings.forEach { add(it.kind.assetClass, Investments.value(it, prices)) }
        return out
    }

    /** The four classes the targets cover, each in percent of their total, rounded; empty with nothing in them. */
    fun liquidPercents(byClass: Map<AssetClass, Long>): Map<AssetClass, Int> {
        val keys = listOf(AssetClass.EQUITY, AssetClass.DEBT, AssetClass.GOLD, AssetClass.CASH)
        val total = keys.sumOf { (byClass[it] ?: 0L).coerceAtLeast(0) }
        if (total <= 0) return emptyMap()
        return keys.associateWith { Math.round((byClass[it] ?: 0L).coerceAtLeast(0) * 100.0 / total).toInt() }
    }

    /** Each class's distance from its target in points (positive means above target); only for valid targets. */
    fun drift(percents: Map<AssetClass, Int>, targets: Targets?): Map<AssetClass, Int> {
        if (targets == null || !targets.valid || percents.isEmpty()) return emptyMap()
        return percents.mapNotNull { (c, p) -> targets.percent(c)?.let { c to (p - it) } }.toMap()
    }

    /** Value by owner: bank balances by their account's owner, typed assets and holdings by theirs. */
    fun byOwner(bankByOwner: Map<Owner, Long>, wealth: Wealth, prices: Map<String, Price>, gold: GoldRates?): Map<Owner, Long> {
        val out = HashMap<Owner, Long>(bankByOwner)
        fun add(o: Owner, v: Long) { out[o] = (out[o] ?: 0L) + v }
        wealth.assets.forEach { add(it.owner, GoldValue.of(it, gold)) }
        wealth.holdings.forEach { add(it.owner, Investments.value(it, prices)) }
        return out.filterValues { it != 0L }
    }
}

/**
 * P22 (1.2.0): money owed back to Don, like an insurance claim or a refund, counted in net worth until it
 * arrives, then matched to the money-in entry on its own.
 */
@Serializable
data class Owed(
    val id: String,
    val what: String,
    val amountPaise: Long,
    val fromWhom: String? = null,
    val createdEpochDay: Long,
    val expectedEpochDay: Long? = null,
    val receivedEpochDay: Long? = null,
    /** The money-in entry it was matched to, by its spend key, so Undo can find it. */
    val receivedKey: String? = null,
    /** Entries Don said were not this money (Undo on a match), so they never match it again. */
    val notKeys: List<String> = emptyList(),
) {
    val open: Boolean get() = receivedEpochDay == null
}

object OwedMatch {
    /** One money-in entry: its key, amount, day and name. */
    data class Credit(val key: String, val amountPaise: Long, val epochDay: Long, val name: String?)

    /**
     * Pairs each open item, oldest first, with the earliest money-in entry on or after the day it was
     * added whose amount is the same, or within 1% (at least ₹1). An entry pays one item only. When the
     * item names who pays, an entry with that name wins over others.
     */
    fun match(owed: List<Owed>, credits: List<Credit>): List<Pair<String, Credit>> {
        val used = HashSet<String>(owed.mapNotNull { it.receivedKey })
        val out = ArrayList<Pair<String, Credit>>()
        for (o in owed.filter { it.open }.sortedBy { it.createdEpochDay }) {
            val slack = maxOf(100L, o.amountPaise / 100)
            val fits = credits.filter { c ->
                c.key !in used && c.key !in o.notKeys && c.epochDay >= o.createdEpochDay && kotlin.math.abs(c.amountPaise - o.amountPaise) <= slack
            }
            val words = o.fromWhom?.lowercase()?.split(Regex("""[^a-z0-9]+"""))?.filter { it.length >= 3 }.orEmpty()
            val named = fits.filter { c -> words.isNotEmpty() && words.any { w -> c.name?.lowercase()?.contains(w) == true } }
            val pick = (named.ifEmpty { fits }).minByOrNull { it.epochDay } ?: continue
            used += pick.key
            out += o.id to pick
        }
        return out
    }
}
