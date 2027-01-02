package com.inbakumar.finance.core.wealth

import com.inbakumar.finance.core.model.Money
import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.pow

/**
 * 1.4.0 (P17): something Don saves toward. What is saved comes on its own from the holdings and
 * assets he links, so he types the target and the date once and nothing after.
 */
@Serializable
data class Goal(
    val id: String,
    val name: String,
    val targetPaise: Long,
    val byEpochDay: Long,
    val holdingIds: List<String> = emptyList(),
    val assetIds: List<String> = emptyList(),
    /** For a goal with nothing linked: what Don says is put aside. */
    val savedPaise: Long = 0,
    /** Yearly growth assumed for what is saved, in percent. */
    val growthPercent: Double = 8.0,
)

/** 1.4.0 (P21, G15): the year Don wants to be free to stop working; null until he sets it. */
@Serializable
data class FreedomPlan(val byYear: Int? = null, val yearsOfSpendToHold: Int = 30)

object Plans {
    data class GoalStatus(val goal: Goal, val savedPaise: Long, val monthsLeft: Int, val monthlyNeededPaise: Long, val onTrack: Boolean, val percent: Int)

    /** Where a goal stands, and the monthly amount that reaches it by its date at its growth rate. */
    fun goal(g: Goal, holdingsValue: Map<String, Long>, assetsValue: Map<String, Long>, today: LocalDate, investedPerMonthPaise: Long? = null): GoalStatus {
        val saved = g.savedPaise + g.holdingIds.sumOf { holdingsValue[it] ?: 0 } + g.assetIds.sumOf { assetsValue[it] ?: 0 }
        val by = LocalDate.ofEpochDay(g.byEpochDay)
        val months = ((by.year - today.year) * 12 + (by.monthValue - today.monthValue)).coerceAtLeast(0)
        val r = g.growthPercent / 1200.0
        val future = saved * (1 + r).pow(months)
        val gap = (g.targetPaise - future).coerceAtLeast(0.0)
        val monthly = when {
            gap <= 0.0 -> 0L
            months == 0 -> gap.toLong()
            r == 0.0 -> (gap / months).toLong()
            else -> (gap * r / ((1 + r).pow(months) - 1)).toLong()
        }
        val onTrack = monthly == 0L || (investedPerMonthPaise != null && investedPerMonthPaise >= monthly)
        val pct = if (g.targetPaise <= 0) 100 else ((saved * 100) / g.targetPaise).toInt().coerceIn(0, 100)
        return GoalStatus(g, saved, months, monthly, onTrack, pct)
    }

    /**
     * G15: the freedom number is [FreedomPlan.yearsOfSpendToHold] years of today's spending (30 years
     * is a common Indian rule, because inflation here runs higher than the US 4% rule assumes).
     * Growth 10% a year and inflation 6% are stated assumptions, not forecasts.
     */
    data class Freedom(
        val numberPaise: Long, val investedPaise: Long, val percent: Int,
        val yearsToFreedom: Int?, val byYearOnTrack: Boolean?, val monthlyNeededPaise: Long?, val coastReached: Boolean,
    )

    fun freedom(plan: FreedomPlan, yearlySpendPaise: Long, investedPaise: Long, investedPerMonthPaise: Long, today: LocalDate, growth: Double = 0.10, inflation: Double = 0.06): Freedom {
        val number = yearlySpendPaise * plan.yearsOfSpendToHold
        val real = (1 + growth) / (1 + inflation) - 1
        // Years until invested money, plus monthly investing, reaches the number in today's rupees.
        var value = investedPaise.toDouble()
        var years: Int? = null
        for (y in 1..60) {
            value = value * (1 + real) + investedPerMonthPaise * 12.0
            if (value >= number) { years = y; break }
        }
        if (investedPaise >= number) years = 0
        val byYear = plan.byYear
        val n = byYear?.let { (it - today.year).coerceAtLeast(0) }
        val onTrack = n?.let { y -> years != null && years <= y }
        val monthlyNeeded = n?.takeIf { it > 0 }?.let { y ->
            val fv = investedPaise * (1 + real).pow(y)
            val gap = (number - fv).coerceAtLeast(0.0)
            if (gap == 0.0) 0L else (gap * real / ((1 + real).pow(y) - 1) / 12).toLong()
        }
        val coast = n != null && n > 0 && investedPaise * (1 + real).pow(n) >= number
        val pct = if (number <= 0) 0 else ((investedPaise * 100) / number).toInt().coerceIn(0, 100)
        return Freedom(number, investedPaise, pct, years, onTrack, monthlyNeeded, coast)
    }

    /** P18: tax-saving room under the old regime this financial year (April to March). Advice only. */
    data class TaxLine(val section: String, val label: String, val usedPaise: Long, val limitPaise: Long) {
        val leftPaise: Long get() = (limitPaise - usedPaise).coerceAtLeast(0)
    }

    fun financialYearStart(today: LocalDate): LocalDate =
        if (today.monthValue >= 4) LocalDate.of(today.year, 4, 1) else LocalDate.of(today.year - 1, 4, 1)

    /**
     * [investedThisYear] is each saving payment this financial year with its words (shop or note);
     * premiums come from the policies. The limits are the Income Tax Act's old-regime limits.
     */
    fun taxTally(investedThisYear: List<Pair<String, Long>>, policies: List<Policy>, epfThisYearPaise: Long): List<TaxLine> {
        fun words(w: String, vararg any: String) = any.any { w.lowercase().contains(it) }
        val c80 = investedThisYear.filter { (w, _) -> words(w, "ppf", "elss", "tax saver", "taxsaver", "sukanya", "nsc", "tax saving fd", "epf", "provident fund") }.sumOf { it.second }
        val nps = investedThisYear.filter { (w, _) -> words(w, "nps", "pension system") }.sumOf { it.second }
        val life = policies.filter { it.kind == PolicyKind.TERM || it.kind == PolicyKind.LIFE }.filter { !it.fromEmployer }.sumOf { it.premiumPaise * (12 / it.everyMonths.coerceIn(1, 12)) }
        val health = policies.filter { it.kind == PolicyKind.HEALTH && !it.fromEmployer }.sumOf { it.premiumPaise * (12 / it.everyMonths.coerceIn(1, 12)) }
        return listOf(
            TaxLine("80C", "PPF, ELSS, EPF, life premiums", c80 + life + epfThisYearPaise, 150_000_00),
            TaxLine("80CCD(1B)", "Your own NPS", nps, 50_000_00),
            TaxLine("80D", "Health insurance premium", health, 25_000_00),
        )
    }

    /** P23: what prepaying a loan saves, so the rate can be weighed against a deposit's. */
    data class LoanAdvice(val loan: Loan, val interestLeftPaise: Long, val prepayPaise: Long, val savedPaise: Long, val monthsSooner: Int, val note: String)

    fun loanAdvice(loan: Loan, today: LocalDate, prepayPaise: Long = 100_000_00): LoanAdvice? {
        val st = LoanMath.status(loan, today)
        if (st.monthsLeft <= 0 || st.outstandingPaise <= 0) return null
        val r = loan.annualRatePercent / 1200.0
        val interestLeft = loan.emiPaise * st.monthsLeft - st.outstandingPaise
        val after = (st.outstandingPaise - prepayPaise).coerceAtLeast(0)
        val monthsAfter = if (after == 0L) 0 else if (r == 0.0) ceil(after.toDouble() / loan.emiPaise).toInt() else
            ceil(-ln(1 - after * r / loan.emiPaise) / ln(1 + r)).toInt().coerceAtLeast(0)
        val interestAfter = (loan.emiPaise * monthsAfter - after).coerceAtLeast(0)
        val saved = (interestLeft - interestAfter).coerceAtLeast(0)
        val note = when {
            loan.annualRatePercent >= 10 -> "At ${"%.2f".format(loan.annualRatePercent)}%, every rupee prepaid earns more than most deposits, with no risk. Prepay before investing spare money."
            loan.annualRatePercent >= 8 -> "At ${"%.2f".format(loan.annualRatePercent)}%, prepaying beats a fixed deposit after tax. Ask the lender for a lower rate too; moving a loan to a cheaper lender is common."
            else -> "At ${"%.2f".format(loan.annualRatePercent)}%, the rate is low; investing spare money may earn more than prepaying."
        }
        return LoanAdvice(loan, interestLeft.coerceAtLeast(0), prepayPaise, saved, (st.monthsLeft - monthsAfter).coerceAtLeast(0), note)
    }

    /** G17: cover against two common rules: term cover about 10 years of income, health cover at least ₹10 lakh. */
    data class Cover(val kind: PolicyKind, val havePaise: Long, val suggestPaise: Long, val note: String) {
        val short: Boolean get() = havePaise < suggestPaise
    }

    fun coverCheck(policies: List<Policy>, yearlyIncomePaise: Long?): List<Cover> {
        val term = policies.filter { it.kind == PolicyKind.TERM }
        val termOwn = term.filter { !it.fromEmployer }.sumOf { it.coverPaise }
        val termJob = term.filter { it.fromEmployer }.sumOf { it.coverPaise }
        val health = policies.filter { it.kind == PolicyKind.HEALTH }
        val healthOwn = health.filter { !it.fromEmployer }.sumOf { it.coverPaise }
        val healthJob = health.filter { it.fromEmployer }.sumOf { it.coverPaise }
        val out = ArrayList<Cover>()
        yearlyIncomePaise?.takeIf { it > 0 }?.let { inc ->
            out += Cover(
                PolicyKind.TERM, termOwn, inc * 10,
                "Term cover of about 10 years of income keeps the family's plans going." +
                    if (termJob > 0) " The ${Money.format(termJob)} from your job ends with the job, so it isn't counted." else "",
            )
        }
        out += Cover(
            PolicyKind.HEALTH, healthOwn, 10_00_000_00,
            "One hospital stay in a city can pass ₹5 lakh, so ₹10 lakh of your own family cover is a common floor." +
                if (healthJob > 0) " Cover from your job (${Money.format(healthJob)}) stops when you leave it." else "",
        )
        return out
    }
}
