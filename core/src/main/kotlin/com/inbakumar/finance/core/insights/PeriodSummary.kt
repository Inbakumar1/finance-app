package com.inbakumar.finance.core.insights

import com.inbakumar.finance.core.insights.MonthInsights.rupees
import com.inbakumar.finance.core.period.FinMonth
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The summary screen (#84): last month, this month, this year and last year, each with its totals,
 * where the money went and a few written lines. It is worked out on the phone from the user's own entries;
 * "Ask my AI" can send the written part to their own assistant for a deeper read.
 */
object PeriodSummary {
    enum class Kind(val label: String) { THIS_MONTH("This month"), LAST_MONTH("Last month"), THIS_YEAR("This year"), LAST_YEAR("Last year") }

    /** One entry as the summary needs it. [regularity] is REGULAR, EXCEPTIONAL or null. */
    data class Entry(
        val timeMillis: Long,
        val amountPaise: Long,
        val spend: Boolean,
        val moneyIn: Boolean,
        val category: String?,
        val regularity: String?,
        val merchant: String?,
    )

    data class Share(val name: String, val paise: Long, val percent: Int)

    data class Summary(
        val kind: Kind,
        /** "December 2026" or "2026". */
        val title: String,
        val from: LocalDate,
        val toExclusive: LocalDate,
        val spendPaise: Long,
        val moneyInPaise: Long,
        val count: Int,
        val regularPaise: Long,
        val exceptionalPaise: Long,
        val unclassifiedPaise: Long,
        val top: List<Share>,
        val biggest: Entry?,
        /** Months with data in this period (1 for a month). */
        val months: Int,
        /** The period it is compared with, and its spend per month. */
        val compareLabel: String?,
        val changePercent: Int?,
        val lines: List<String>,
    ) {
        val netPaise: Long get() = moneyInPaise - spendPaise
        val perMonthPaise: Long get() = if (months <= 0) spendPaise else spendPaise / months
    }

    private val dayFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun build(entries: List<Entry>, today: LocalDate, zone: ZoneId, startDay: Int = 1): List<Summary> {
        val thisMonth = FinMonth.of(today, startDay)
        fun monthRange(m: YearMonth) = FinMonth.start(m, startDay) to FinMonth.endExclusive(m, startDay)
        fun yearRange(y: Int) = FinMonth.start(YearMonth.of(y, 1), startDay) to FinMonth.start(YearMonth.of(y + 1, 1), startDay)
        val monthName = { m: YearMonth -> m.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + m.year }

        val thisYear = thisMonth.year
        // This year runs to today, so it is compared month for month with last year.
        val monthsThisYear = thisMonth.monthValue
        return listOf(
            make(Kind.THIS_MONTH, monthName(thisMonth), monthRange(thisMonth), 1,
                monthRange(thisMonth.minusMonths(1)), 1, "last month", entries, zone),
            make(Kind.LAST_MONTH, monthName(thisMonth.minusMonths(1)), monthRange(thisMonth.minusMonths(1)), 1,
                monthRange(thisMonth.minusMonths(2)), 1, monthName(thisMonth.minusMonths(2)), entries, zone),
            make(Kind.THIS_YEAR, thisYear.toString(), yearRange(thisYear), monthsThisYear,
                yearRange(thisYear - 1), 12, "last year's monthly average", entries, zone),
            make(Kind.LAST_YEAR, (thisYear - 1).toString(), yearRange(thisYear - 1), 12,
                yearRange(thisYear - 2), 12, "${thisYear - 2}'s monthly average", entries, zone),
        )
    }

    private fun make(
        kind: Kind,
        title: String,
        range: Pair<LocalDate, LocalDate>,
        months: Int,
        compare: Pair<LocalDate, LocalDate>,
        compareMonths: Int,
        compareLabel: String,
        all: List<Entry>,
        zone: ZoneId,
    ): Summary {
        fun inRange(e: Entry, r: Pair<LocalDate, LocalDate>): Boolean {
            val d = Instant.ofEpochMilli(e.timeMillis).atZone(zone).toLocalDate()
            return !d.isBefore(r.first) && d.isBefore(r.second)
        }
        val period = all.filter { inRange(it, range) }
        val spends = period.filter { it.spend }
        val spend = spends.sumOf { it.amountPaise }
        val moneyIn = period.filter { it.moneyIn }.sumOf { it.amountPaise }
        val regular = spends.filter { it.regularity == "REGULAR" }.sumOf { it.amountPaise }
        val exceptional = spends.filter { it.regularity == "EXCEPTIONAL" }.sumOf { it.amountPaise }
        val top = spends.groupBy { it.category?.trim()?.ifEmpty { null } ?: "Uncategorised" }
            .map { (name, list) -> name to list.sumOf { it.amountPaise } }
            .sortedByDescending { it.second }.take(5)
            .map { (name, paise) -> Share(name, paise, if (spend > 0) ((paise * 100) / spend).toInt() else 0) }
        val biggest = spends.maxByOrNull { it.amountPaise }
        val before = all.filter { it.spend && inRange(it, compare) }
        val beforePerMonth = if (before.isEmpty()) null else before.sumOf { it.amountPaise } / compareMonths
        val perMonth = if (months <= 0) spend else spend / months
        val change = beforePerMonth?.takeIf { it > 0 && spend > 0 }?.let { (((perMonth - it) * 100) / it).toInt() }

        val lines = ArrayList<String>()
        if (spends.isEmpty()) {
            lines += "No spends recorded for $title yet."
        } else {
            lines += "You spent ${rupees(spend)} across ${spends.size} spends" +
                (if (months > 1) ", about ${rupees(perMonth)} a month." else ".")
            if (moneyIn > 0) {
                val net = moneyIn - spend
                lines += if (net >= 0) {
                    "Money in was ${rupees(moneyIn)}, so you kept ${rupees(net)} (${(net * 100 / moneyIn)}%)."
                } else {
                    "You spent ${rupees(-net)} more than the ${rupees(moneyIn)} that came in."
                }
            }
            if (change != null) {
                lines += when {
                    change > 0 -> "That's $change% more a month than $compareLabel."
                    change < 0 -> "That's ${-change}% less a month than $compareLabel."
                    else -> "That's level with $compareLabel."
                }
            }
            if (top.isNotEmpty()) {
                lines += "Most went on " + top.take(3).joinToString(", ") { "${it.name} ${rupees(it.paise)} (${it.percent}%)" } + "."
            }
            if (exceptional > 0) lines += "One-offs came to ${rupees(exceptional)}, ${exceptional * 100 / spend}% of spending."
            val unsorted = spend - regular - exceptional
            if (unsorted * 5 > spend) {
                lines += "${rupees(unsorted)} isn't marked Regular or Exceptional yet; marking it makes this summary sharper."
            }
            biggest?.let { b ->
                val day = Instant.ofEpochMilli(b.timeMillis).atZone(zone).toLocalDate().format(dayFormat)
                lines += "Biggest single spend: ${rupees(b.amountPaise)}" + (b.merchant?.trim()?.ifEmpty { null }?.let { " at $it" } ?: "") + " on $day."
            }
        }
        return Summary(
            kind, title, range.first, range.second, spend, moneyIn, spends.size, regular, exceptional,
            spend - regular - exceptional, top, biggest, months, compareLabel, change, lines,
        )
    }

    /** The whole summary as plain text, for "Ask my AI" and the report. No card or account numbers. */
    fun asText(summaries: List<Summary>): String = buildString {
        append("Aagaaru spending summary\n")
        summaries.forEach { s ->
            append("\n").append(s.kind.label).append(" (").append(s.title).append(")\n")
            s.lines.forEach { append("- ").append(it).append('\n') }
        }
    }
}
