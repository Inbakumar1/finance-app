package com.inbakumar.finance.core.budget

import java.time.YearMonth

/**
 * Don's one fixed monthly budget. Each change is kept with the month it starts from, so past
 * months keep the budget they had. Nothing carries forward from one month to the next.
 */
object MonthlyBudget {
    data class Change(val fromMonth: YearMonth, val amountPaise: Long)

    /** The budget for [month]: the latest change from that month or before, or null when none. */
    fun forMonth(changes: List<Change>, month: YearMonth): Long? =
        changes.filter { !it.fromMonth.isAfter(month) }.maxByOrNull { it.fromMonth }?.amountPaise?.takeIf { it > 0 }

    /** Days left in [month] from [dayOfMonth], today included. */
    fun daysLeft(month: YearMonth, dayOfMonth: Int): Int = (month.lengthOfMonth() - dayOfMonth + 1).coerceAtLeast(1)

    /** Days left in [today]'s spending month, today included, for a month starting on [startDay]. */
    fun daysLeft(today: java.time.LocalDate, startDay: Int): Int = com.inbakumar.finance.core.period.FinMonth.daysLeft(today, startDay)
}
