package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.period.FinMonth
import java.time.LocalDate

/** One line of the Insights card (item 21). [tone] colours it: good, a warning, or plain. */
data class InsightLine(val kind: Kind, val text: String, val tone: Tone) {
    enum class Kind { BUDGET, PROJECTION, TOP_CATEGORY, ONE_OFFS, LAST_MONTH }
    enum class Tone { GOOD, WARN, PLAIN }
}

/**
 * This month in a few plain lines: budget status, where the month is heading, the biggest category,
 * how much went on one-offs and how it compares with last month. Each line shows only when its
 * figures exist; the month-end projection waits for 10 days of the month.
 */
object MonthInsights {
    const val PROJECTION_MIN_DAYS = 10

    fun build(
        spentPaise: Long,
        monthlyBudgetPaise: Long?,
        averagePaise: Long,
        lastMonthPaise: Long?,
        topCategory: Pair<String, Long>?,
        exceptionalPaise: Long,
        today: LocalDate,
        startDay: Int = 1,
    ): List<InsightLine> {
        val out = ArrayList<InsightLine>()
        val month = FinMonth.of(today, startDay)
        val dayIndex = FinMonth.dayIndex(today, startDay)
        val length = FinMonth.length(month, startDay)
        val daysLeft = FinMonth.daysLeft(today, startDay)
        if (monthlyBudgetPaise != null && monthlyBudgetPaise > 0) {
            val left = monthlyBudgetPaise - spentPaise
            out += if (left >= 0) {
                InsightLine(
                    InsightLine.Kind.BUDGET,
                    "${rupees(left)} of your ${rupees(monthlyBudgetPaise)} budget is left, about ${rupees(left / daysLeft)} a day for $daysLeft days.",
                    InsightLine.Tone.GOOD,
                )
            } else {
                InsightLine(InsightLine.Kind.BUDGET, "${rupees(-left)} over your ${rupees(monthlyBudgetPaise)} budget.", InsightLine.Tone.WARN)
            }
        }
        if (dayIndex >= PROJECTION_MIN_DAYS && spentPaise > 0) {
            val projected = spentPaise * length / dayIndex
            val against = when {
                monthlyBudgetPaise != null && monthlyBudgetPaise > 0 -> monthlyBudgetPaise to "budget"
                averagePaise > 0 -> averagePaise to "usual month"
                else -> null
            }
            val tone = when {
                against == null -> InsightLine.Tone.PLAIN
                projected > against.first -> InsightLine.Tone.WARN
                else -> InsightLine.Tone.GOOD
            }
            val tail = against?.let { (base, name) ->
                val diff = projected - base
                if (diff > 0) ", ${rupees(diff)} above your $name" else ", ${rupees(-diff)} under your $name"
            } ?: ""
            out += InsightLine(InsightLine.Kind.PROJECTION, "At this pace the month ends near ${rupees(projected)}$tail.", tone)
        }
        if (topCategory != null && topCategory.second > 0 && spentPaise > 0) {
            val pct = Insights.percentOf(topCategory.second, spentPaise) ?: 0
            out += InsightLine(
                InsightLine.Kind.TOP_CATEGORY,
                "${topCategory.first} is the biggest share: ${rupees(topCategory.second)}, $pct% of the month.",
                InsightLine.Tone.PLAIN,
            )
        }
        if (exceptionalPaise > 0 && spentPaise > 0) {
            val pct = Insights.percentOf(exceptionalPaise, spentPaise) ?: 0
            out += InsightLine(
                InsightLine.Kind.ONE_OFFS,
                "One-off spends are ${rupees(exceptionalPaise)}, $pct% of the month.",
                if (pct >= 40) InsightLine.Tone.WARN else InsightLine.Tone.PLAIN,
            )
        }
        if (lastMonthPaise != null && lastMonthPaise > 0) {
            val sameDays = lastMonthPaise * dayIndex.coerceAtMost(length) / length
            val diff = spentPaise - sameDays
            out += InsightLine(
                InsightLine.Kind.LAST_MONTH,
                "Last month was ${rupees(lastMonthPaise)}. By this day it would have been about ${rupees(sameDays)}, " +
                    (if (diff > 0) "so you're ${rupees(diff)} ahead of it." else "so you're ${rupees(-diff)} behind it."),
                if (diff > 0) InsightLine.Tone.WARN else InsightLine.Tone.GOOD,
            )
        }
        return out
    }

    /** "₹1,23,456" in the Indian way, whole rupees. */
    fun rupees(paise: Long): String {
        val neg = paise < 0
        val s = (kotlin.math.abs(paise) / 100).toString()
        val body = if (s.length <= 3) s else s.dropLast(3).reversed().chunked(2).joinToString(",").reversed() + "," + s.takeLast(3)
        return (if (neg) "-" else "") + "₹" + body
    }
}
