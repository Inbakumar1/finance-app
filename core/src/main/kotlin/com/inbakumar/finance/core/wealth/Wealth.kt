package com.inbakumar.finance.core.wealth

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/**
 * What Don owns and owes beyond his bank entries (0.15.0): assets he types in (F15), loans (F11) and
 * insurance policies (F12). Kept on the phone only, in one sealed file.
 */
@Serializable
data class Wealth(
    val assets: List<Asset> = emptyList(),
    val loans: List<Loan> = emptyList(),
    val policies: List<Policy> = emptyList(),
    /** P16 (1.2.0): funds, stocks and schemes. */
    val holdings: List<Holding> = emptyList(),
    /** P22 (1.2.0): money owed back to Don. */
    val owed: List<Owed> = emptyList(),
    /** P19 (1.2.0): the mix Don aims for; null until he sets it. */
    val targets: Targets? = null,
    /** P17 (1.4.0): what he saves toward. */
    val goals: List<Goal> = emptyList(),
    /** P21, G15 (1.4.0): when he wants to be free to stop working. */
    val freedom: FreedomPlan = FreedomPlan(),
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): Wealth = runCatching { json.decodeFromString<Wealth>(text) }.getOrDefault(Wealth())
        fun toJson(w: Wealth): String = json.encodeToString(w)
    }
}

/** Kinds of asset Don can type in. Gold counts once, here, and nowhere else (T14). */
@Serializable
enum class AssetKind(val label: String) {
    GOLD("Gold"), DEPOSIT("Fixed or recurring deposit"), PF("Provident fund"), INVESTMENT("Shares or funds"),
    PROPERTY("Property"), CASH("Cash at home"), OTHER("Other"),
}

@Serializable
data class Asset(
    val id: String,
    val name: String,
    val kind: AssetKind,
    val valuePaise: Long,
    /** The day the value was last set, so an old figure can be flagged. */
    val asOfEpochDay: Long,
    /** Counts towards the emergency fund. Don's gold is his emergency fund, so gold starts as true. */
    val emergency: Boolean = kind == AssetKind.GOLD,
    /** P2 (1.1): for gold, its weight in grams; the value then follows the day's rate. */
    val grams: Double? = null,
    /** P2 (1.1): for gold, its purity in karat (24, 22, 18 or another). */
    val karat: Int? = null,
    /** P19 (1.2.0): whose it is. */
    val owner: Owner = Owner.YOU,
    /** P19 (1.2.0): what was paid, for a home shown at cost beside its market value. */
    val costPaise: Long? = null,
) {
    /** True for gold weighed in grams, whose value comes from [GoldRates] rather than [valuePaise]. */
    val byWeight: Boolean get() = kind == AssetKind.GOLD && grams != null && grams > 0 && karat != null && karat in 1..24
}

/**
 * P2 (1.1): the day's gold rates per gram, written by Don's morning task into the file the app already
 * reads, so the app stays offline. [rate22] and [rate18] may be missing; then they follow from 24K.
 */
@Serializable
data class GoldRates(
    val epochDay: Long,
    val rate24Paise: Long,
    val rate22Paise: Long? = null,
    val rate18Paise: Long? = null,
    val source: String? = null,
) {
    /** The rate per gram for [karat]: the given 22K or 18K rate, else 24K scaled by purity. */
    fun perGram(karat: Int): Long = when (karat) {
        24 -> rate24Paise
        22 -> rate22Paise ?: rate24Paise * 22 / 24
        18 -> rate18Paise ?: rate24Paise * 18 / 24
        else -> rate24Paise * karat.coerceIn(1, 24) / 24
    }

    /** A rate more than 3 days old is shown with its date, so an old figure is never taken as today's. */
    fun isStale(todayEpochDay: Long): Boolean = todayEpochDay - epochDay > 3

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        fun fromJson(text: String): GoldRates? = runCatching { json.decodeFromString<GoldRates>(text) }.getOrNull()
        fun toJson(r: GoldRates): String = json.encodeToString(r)
    }
}

object GoldValue {
    /**
     * What an asset is worth: gold by weight is grams × the day's rate for its karat; with no rate yet it
     * keeps the last value Don saw ([Asset.valuePaise]). Everything else is its typed value.
     */
    fun of(asset: Asset, rates: GoldRates?): Long {
        if (!asset.byWeight || rates == null) return asset.valuePaise
        return Math.round(asset.grams!! * rates.perGram(asset.karat!!))
    }
}

@Serializable
data class Loan(
    val id: String,
    val name: String,
    val principalPaise: Long,
    /** Yearly interest rate in percent, such as 8.5. */
    val annualRatePercent: Double,
    val emiPaise: Long,
    val firstEmiEpochDay: Long,
    val months: Int,
)

@Serializable
enum class PolicyKind(val label: String) { TERM("Term life"), HEALTH("Health"), VEHICLE("Vehicle"), LIFE("Life savings plan"), HOME("Home"), OTHER("Other") }

@Serializable
data class Policy(
    val id: String,
    val name: String,
    val kind: PolicyKind,
    val premiumPaise: Long,
    /** Months between premiums: 12 for yearly. */
    val everyMonths: Int = 12,
    val renewalEpochDay: Long,
    val coverPaise: Long,
    val nomineeNoted: Boolean = false,
    /** T15: Don confirmed this cover is his choice, not just looked at the policy. */
    val decided: Boolean = false,
    /** Cover that comes with the job and ends with it: kept visible so it is never mistaken for his own. */
    val fromEmployer: Boolean = false,
)

/** F11: where one loan stands on a day. */
data class LoanStatus(
    val paidEmis: Int,
    val monthsLeft: Int,
    val outstandingPaise: Long,
    val interestPaidPaise: Long,
    val payoffDate: LocalDate,
)

object LoanMath {
    /** EMIs due on or before [today] (the first is on [Loan.firstEmiEpochDay]), at most the loan's months. */
    fun paidEmis(loan: Loan, today: LocalDate): Int {
        val first = LocalDate.ofEpochDay(loan.firstEmiEpochDay)
        if (today.isBefore(first)) return 0
        var k = 0
        while (k < loan.months && !first.plusMonths(k.toLong()).isAfter(today)) k++
        return k
    }

    /** Balance after [k] EMIs on a reducing-balance loan. Never below zero. */
    fun outstandingAfter(loan: Loan, k: Int): Long {
        val p = loan.principalPaise.toDouble()
        val r = loan.annualRatePercent / 1200.0
        val b = if (r == 0.0) p - k * loan.emiPaise else {
            val g = Math.pow(1 + r, k.toDouble())
            p * g - loan.emiPaise * (g - 1) / r
        }
        return if (k >= loan.months) 0L else b.coerceAtLeast(0.0).toLong()
    }

    fun status(loan: Loan, today: LocalDate): LoanStatus {
        val k = paidEmis(loan, today)
        val left = outstandingAfter(loan, k)
        val principalRepaid = loan.principalPaise - left
        return LoanStatus(
            paidEmis = k,
            monthsLeft = loan.months - k,
            outstandingPaise = left,
            interestPaidPaise = (k * loan.emiPaise - principalRepaid).coerceAtLeast(0),
            payoffDate = LocalDate.ofEpochDay(loan.firstEmiEpochDay).plusMonths((loan.months - 1).toLong()),
        )
    }
}

/** F12: the next renewal on or after [today], stepping by the policy's premium interval. */
fun Policy.nextRenewal(today: LocalDate): LocalDate {
    var d = LocalDate.ofEpochDay(renewalEpochDay)
    var guard = 0
    while (d.isBefore(today) && guard++ < 600) d = d.plusMonths(everyMonths.coerceIn(1, 120).toLong())
    return d
}

/** F15: one figure for where Don stands, with its parts. */
data class NetWorth(
    val bankPaise: Long,
    val assetsPaise: Long,
    val cardDuesPaise: Long,
    val loansPaise: Long,
    /** Assets marked for emergencies (gold by default). */
    val emergencyPaise: Long,
    /** How much of [emergencyPaise] is gold (T14). */
    val emergencyGoldPaise: Long,
    /** P3 (1.1): assets by kind, for the own-against-owe breakdown. */
    val assetsByKind: Map<AssetKind, Long> = emptyMap(),
    /** P16 (1.2.0): funds, stocks and schemes at the newest prices. */
    val investmentsPaise: Long = 0,
    /** P22 (1.2.0): money owed back to Don that hasn't come yet. */
    val owedPaise: Long = 0,
) {
    val totalPaise: Long get() = bankPaise + assetsPaise + investmentsPaise + owedPaise - cardDuesPaise - loansPaise

    /** F18: months the emergency fund would cover at [monthlySpendPaise]; null when there is no spending figure. */
    fun emergencyMonths(monthlySpendPaise: Long): Double? =
        if (monthlySpendPaise <= 0) null else emergencyPaise.toDouble() / monthlySpendPaise

    companion object {
        /**
         * [bankBalances] are the newest balances bank SMS gave, one per account; [cardDues] the unpaid card
         * bills. Gold and other assets come only from what Don typed in, so each is counted once.
         */
        fun of(
            bankBalances: List<Long>,
            cardDues: List<Long>,
            wealth: Wealth,
            today: LocalDate,
            gold: GoldRates? = null,
            prices: Map<String, Price> = emptyMap(),
        ): NetWorth {
            fun value(a: Asset) = GoldValue.of(a, gold)
            val emergency = wealth.assets.filter { it.emergency }
            return NetWorth(
                bankPaise = bankBalances.sum(),
                assetsPaise = wealth.assets.sumOf(::value),
                cardDuesPaise = cardDues.sum(),
                loansPaise = wealth.loans.sumOf { LoanMath.status(it, today).outstandingPaise },
                emergencyPaise = emergency.sumOf(::value),
                emergencyGoldPaise = emergency.filter { it.kind == AssetKind.GOLD }.sumOf(::value),
                assetsByKind = wealth.assets.groupBy { it.kind }.mapValues { (_, list) -> list.sumOf(::value) },
                investmentsPaise = Investments.totalValue(wealth.holdings, prices),
                owedPaise = wealth.owed.filter { it.open }.sumOf { it.amountPaise },
            )
        }
    }
}

/** G14: the share of money in that was kept, in percent; null with no money in. */
fun savingsRatePercent(moneyInPaise: Long, spentPaise: Long): Int? =
    if (moneyInPaise <= 0) null else Math.round((moneyInPaise - spentPaise) * 100.0 / moneyInPaise).toInt()
