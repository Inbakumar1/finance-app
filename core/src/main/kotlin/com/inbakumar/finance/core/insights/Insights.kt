package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.period.FinMonth

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** One spend reduced to what the charts need. */
data class SpendPoint(val timeMillis: Long, val amountPaise: Long, val category: String)

/** Total spend in one month. */
data class MonthTotal(val month: YearMonth, val totalPaise: Long)

/** One slice of the month's donut. [category] is [OTHER] for the small ones grouped together. */
data class Slice(val category: String, val totalPaise: Long, val percent: Int)

/**
 * Small sums behind the Home cards and the Expenses charts.
 */
object Insights {
    const val OTHER = "Other"

    /** Totals for the [count] months ending with [last], oldest first, months without spends as 0. */
    fun monthlyTotals(points: List<SpendPoint>, last: YearMonth, count: Int, zone: ZoneId, startDay: Int = 1): List<MonthTotal> {
        require(count > 0) { "count must be positive" }
        val first = last.minusMonths((count - 1).toLong())
        val sums = HashMap<YearMonth, Long>()
        for (p in points) {
            val m = FinMonth.of(p.timeMillis, zone, startDay)
            if (m.isBefore(first) || m.isAfter(last)) continue
            sums[m] = (sums[m] ?: 0L) + p.amountPaise
        }
        return (0 until count).map { i -> first.plusMonths(i.toLong()).let { MonthTotal(it, sums[it] ?: 0L) } }
    }

    /**
     * The average of complete months before [current] that had any spend, or 0 with none.
     * Empty months are left out so a month before the first import doesn't pull the average down.
     */
    fun averageOfCompleteMonths(totals: List<MonthTotal>, current: YearMonth): Long {
        val done = totals.filter { it.month.isBefore(current) && it.totalPaise > 0 }
        return if (done.isEmpty()) 0L else done.sumOf { it.totalPaise } / done.size
    }

    /**
     * The average of the last [months] complete months before [current] that had any spend
     * (Settings > Average duration: 3, 6 or 12). Empty months are left out, as above.
     */
    fun averageOfLast(totals: List<MonthTotal>, current: YearMonth, months: Int): Long {
        val done = totals.filter { it.month.isBefore(current) && !it.month.isBefore(current.minusMonths(months.toLong())) && it.totalPaise > 0 }
        return if (done.isEmpty()) 0L else done.sumOf { it.totalPaise } / done.size
    }

    /** [value] as a whole percent of [base], or null when there is no base. */
    fun percentOf(value: Long, base: Long): Int? = if (base <= 0) null else ((value * 100 + base / 2) / base).toInt()

    /**
     * What can still be spent per day for the rest of the month, today included, to stay within
     * [budgetPaise]. Zero once the budget is used up.
     */
    fun safePerDay(budgetPaise: Long, spentPaise: Long, today: LocalDate, startDay: Int = 1): Long {
        val left = budgetPaise - spentPaise
        if (left <= 0) return 0L
        val daysLeft = FinMonth.daysLeft(today, startDay)
        return left / daysLeft
    }

    /**
     * Donut slices, biggest first. Categories beyond [maxSlices] - 1, or under 2% of the total,
     * are joined into one [OTHER] slice so the chart stays readable.
     */
    fun slices(byCategory: Map<String, Long>, maxSlices: Int = 8): List<Slice> {
        val positive = byCategory.filterValues { it > 0 }.toList().sortedByDescending { it.second }
        val total = positive.sumOf { it.second }
        if (total <= 0) return emptyList()
        val keep = positive.take(maxSlices - 1).filter { it.second * 50 >= total }
        val rest = positive.drop(keep.size).sumOf { it.second }
        val all = keep + if (rest > 0) listOf(OTHER to rest) else emptyList()
        return all.map { (c, v) -> Slice(c, v, ((v * 100 + total / 2) / total).toInt()) }
    }
}
