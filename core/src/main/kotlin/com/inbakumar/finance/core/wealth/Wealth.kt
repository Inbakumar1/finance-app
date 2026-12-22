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
)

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
) {
    val totalPaise: Long get() = bankPaise + assetsPaise - cardDuesPaise - loansPaise

    /** F18: months the emergency fund would cover at [monthlySpendPaise]; null when there is no spending figure. */
    fun emergencyMonths(monthlySpendPaise: Long): Double? =
        if (monthlySpendPaise <= 0) null else emergencyPaise.toDouble() / monthlySpendPaise

    companion object {
        /**
         * [bankBalances] are the newest balances bank SMS gave, one per account; [cardDues] the unpaid card
         * bills. Gold and other assets come only from what Don typed in, so each is counted once.
         */
        fun of(bankBalances: List<Long>, cardDues: List<Long>, wealth: Wealth, today: LocalDate): NetWorth {
            val emergency = wealth.assets.filter { it.emergency }
            return NetWorth(
                bankPaise = bankBalances.sum(),
                assetsPaise = wealth.assets.sumOf { it.valuePaise },
                cardDuesPaise = cardDues.sum(),
                loansPaise = wealth.loans.sumOf { LoanMath.status(it, today).outstandingPaise },
                emergencyPaise = emergency.sumOf { it.valuePaise },
                emergencyGoldPaise = emergency.filter { it.kind == AssetKind.GOLD }.sumOf { it.valuePaise },
            )
        }
    }
}

/** G14: the share of money in that was kept, in percent; null with no money in. */
fun savingsRatePercent(moneyInPaise: Long, spentPaise: Long): Int? =
    if (moneyInPaise <= 0) null else Math.round((moneyInPaise - spentPaise) * 100.0 / moneyInPaise).toInt()
