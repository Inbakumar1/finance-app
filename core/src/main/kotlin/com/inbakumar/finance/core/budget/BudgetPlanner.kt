package com.inbakumar.finance.core.budget

import com.inbakumar.finance.core.period.FinMonth

import com.inbakumar.finance.core.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

const val UNCATEGORISED = "Uncategorised"

/** The category a spend is budgeted under. Blank categories share one bucket. */
fun budgetCategory(raw: String?): String = raw?.trim()?.ifEmpty { null } ?: UNCATEGORISED

data class BudgetSuggestion(
    val category: String,
    /** Suggested monthly budget, rounded up. */
    val monthlyPaise: Long,
    /** How many of the looked-at months had any spend in this category. */
    val monthsWithSpend: Int,
    val medianPaise: Long,
    val highestPaise: Long,
)

/**
 * Suggests a monthly budget per category from past spending.
 *
 * It looks at the last [lookbackMonths] complete calendar months (the current month is left out,
 * because it is not over). The budget is the median month, months with no spend counted as zero,
 * rounded up to the next [roundToPaise]. The median is used, not the average, so one big one-off
 * spend (a phone, a trip) doesn't set the bar for every month. Categories with spend in fewer than
 * [minMonths] months are left out: they are one-offs, not habits.
 */
class BudgetPlanner(
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
    private val lookbackMonths: Int = 6,
    private val minMonths: Int = 3,
    private val roundToPaise: Long = 500_00,
    private val startDay: Int = 1,
) {
    fun suggest(spends: List<Transaction>, today: LocalDate): List<BudgetSuggestion> {
        val current = FinMonth.of(today, startDay)
        val months = (1..lookbackMonths).map { current.minusMonths(it.toLong()) }
        val monthSet = months.toSet()
        val totals = HashMap<String, LongArray>()
        for (t in spends) {
            if (!t.kind.isSpend || t.amountPaise <= 0) continue
            val month = FinMonth.of(t.time.atZone(zone).toLocalDate(), startDay)
            if (month !in monthSet) continue
            val row = totals.getOrPut(budgetCategory(t.category)) { LongArray(lookbackMonths) }
            row[months.indexOf(month)] += t.amountPaise
        }
        return totals.mapNotNull { (category, byMonth) ->
            val active = byMonth.count { it > 0 }
            if (active < minMonths) return@mapNotNull null
            val median = median(byMonth)
            BudgetSuggestion(
                category = category,
                monthlyPaise = roundUp(median),
                monthsWithSpend = active,
                medianPaise = median,
                highestPaise = byMonth.max(),
            )
        }.sortedByDescending { it.monthlyPaise }
    }

    private fun median(values: LongArray): Long {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private fun roundUp(paise: Long): Long =
        maxOf(roundToPaise, ((paise + roundToPaise - 1) / roundToPaise) * roundToPaise)
}

/** The alert steps, in percent of the budget. */
val ALERT_LEVELS = listOf(70, 90, 100)

/** The highest alert step [spentPaise] has reached, or null below 70%. */
fun alertLevel(spentPaise: Long, budgetPaise: Long): Int? {
    if (budgetPaise <= 0) return null
    return ALERT_LEVELS.lastOrNull { spentPaise * 100 >= budgetPaise * it }
}
