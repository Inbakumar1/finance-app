package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.period.FinMonth
import java.time.LocalDate

/**
 * One number for the month (C1, 0.10.0): what can still be spent once the bills still due this
 * month are set aside, from money in, or from Don's monthly budget when no money in is known yet.
 * With it, a month-end forecast at the pace so far, once [MIN_DAYS_FOR_FORECAST] days have passed.
 * Savings goals join this in 0.11.0.
 */
object SafeToSpend {
    const val MIN_DAYS_FOR_FORECAST = 7

    data class Result(
        /** Money in, or the monthly budget when [fromBudget]. */
        val basePaise: Long,
        val fromBudget: Boolean,
        val spentPaise: Long,
        val billsDuePaise: Long,
        /** What is left to spend after the bills; negative when the month is already over. */
        val safePaise: Long,
        val perDayPaise: Long,
        val daysLeft: Int,
        /** Where spending ends at this pace, or null before [MIN_DAYS_FOR_FORECAST] days. */
        val forecastSpentPaise: Long?,
    )

    /** Null when there is neither money in nor a monthly budget to measure against. */
    fun of(
        moneyInPaise: Long,
        monthlyBudgetPaise: Long?,
        spentPaise: Long,
        billsDuePaise: Long,
        today: LocalDate,
        startDay: Int = 1,
    ): Result? {
        val fromBudget = moneyInPaise <= 0
        val base = if (fromBudget) monthlyBudgetPaise?.takeIf { it > 0 } ?: return null else moneyInPaise
        val month = FinMonth.of(today, startDay)
        val daysLeft = FinMonth.daysLeft(today, startDay)
        val dayIndex = FinMonth.dayIndex(today, startDay)
        val length = FinMonth.length(month, startDay)
        val safe = base - spentPaise - billsDuePaise
        val forecast = if (dayIndex >= MIN_DAYS_FOR_FORECAST && spentPaise > 0) spentPaise * length / dayIndex else null
        return Result(
            basePaise = base,
            fromBudget = fromBudget,
            spentPaise = spentPaise,
            billsDuePaise = billsDuePaise,
            safePaise = safe,
            perDayPaise = if (safe > 0) safe / daysLeft else 0,
            daysLeft = daysLeft,
            forecastSpentPaise = forecast,
        )
    }
}
