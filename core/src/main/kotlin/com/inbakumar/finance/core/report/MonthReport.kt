package com.inbakumar.finance.core.report

import com.inbakumar.finance.core.period.FinMonth

import com.inbakumar.finance.core.budget.budgetCategory
import com.inbakumar.finance.core.model.Transaction
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

const val UNKNOWN_MERCHANT = "Unknown merchant"

/** One category that went past its budget. */
data class Overrun(val category: String, val spentPaise: Long, val budgetPaise: Long) {
    val overByPaise: Long get() = spentPaise - budgetPaise
}

/** A merchant inside a category that spent more than usual. */
data class MerchantRise(val merchant: String, val spentPaise: Long, val typicalPaise: Long, val count: Int) {
    val risePaise: Long get() = spentPaise - typicalPaise
}

/** A category that spent more (or, in [MonthReport.savings], less) than its typical month. */
data class CategoryChange(
    val category: String,
    val spentPaise: Long,
    val typicalPaise: Long,
    /** The merchants behind a rise, biggest first. Empty for savings. */
    val merchants: List<MerchantRise> = emptyList(),
) {
    val changePaise: Long get() = spentPaise - typicalPaise
}

/** A single big spend at a merchant not seen in the months before. */
data class OneOff(val merchant: String, val category: String, val amountPaise: Long, val date: LocalDate)

/**
 * What went wrong (and right) in one month.
 *
 * "Typical" is the median of the [lookbackMonths] months before, zero months counted, the same
 * rule the budgets use. For the current month, only days up to [throughDay] are compared in
 * every month, so a half-finished month is set against the same half of earlier months.
 */
data class MonthReport(
    val month: YearMonth,
    val isComplete: Boolean,
    /** The last day of the month that is counted. */
    val throughDay: Int,
    val totalPaise: Long,
    val typicalTotalPaise: Long,
    /** Sum of all budgets; 0 when none are set. Not cut down for a half-finished month. */
    val budgetTotalPaise: Long,
    val overruns: List<Overrun>,
    val rises: List<CategoryChange>,
    val savings: List<CategoryChange>,
    val oneOffs: List<OneOff>,
    /** How many earlier months had any spend, so the screen can say when history is thin. */
    val historyMonths: Int,
) {
    val changePaise: Long get() = totalPaise - typicalTotalPaise
}

class MonthReporter(
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
    private val lookbackMonths: Int = 6,
    private val maxRises: Int = 5,
    private val maxMerchants: Int = 3,
    private val maxSavings: Int = 3,
    /** A rise smaller than this is noise, not news. */
    private val minRisePaise: Long = 500_00,
    /** A single spend at a new merchant at or above this is called out as a one-off. */
    private val oneOffPaise: Long = 5_000_00,
    private val maxOneOffs: Int = 5,
    /** Day Don's spending month starts on (Settings), 1 for calendar months. */
    private val startDay: Int = 1,
) {
    /**
     * [spends] must cover [month] and the [lookbackMonths] months before it; anything else is ignored.
     * [budgets] maps category to monthly budget in paise.
     */
    fun report(spends: List<Transaction>, month: YearMonth, today: LocalDate, budgets: Map<String, Long>): MonthReport {
        val current = FinMonth.of(today, startDay)
        require(!month.isAfter(current)) { "A report can't be made for a month that hasn't started." }
        val isComplete = month.isBefore(current)
        val throughDay = if (isComplete) FinMonth.length(month, startDay) else FinMonth.dayIndex(today, startDay)
        val earlier = (1..lookbackMonths).map { month.minusMonths(it.toLong()) }

        val thisMonth = ArrayList<Transaction>()
        // category -> spend per earlier month; merchant key -> spend per earlier month
        val catHistory = HashMap<String, LongArray>()
        val merchantHistory = HashMap<String, LongArray>()
        val earlierTotals = LongArray(lookbackMonths)
        for (t in spends) {
            if (!t.kind.isSpend || t.amountPaise <= 0) continue
            val date = t.time.atZone(zone).toLocalDate()
            val m = FinMonth.of(date, startDay)
            val day = FinMonth.dayIndex(date, startDay)
            if (m == month) {
                if (day <= throughDay) thisMonth += t
                continue
            }
            val i = earlier.indexOf(m)
            // A finished month is set against whole earlier months; the current one against the same days.
            val cut = if (isComplete) FinMonth.length(m, startDay) else throughDay
            if (i < 0 || day > cut) continue
            earlierTotals[i] += t.amountPaise
            catHistory.getOrPut(budgetCategory(t.category)) { LongArray(lookbackMonths) }[i] += t.amountPaise
            merchantHistory.getOrPut(merchantKey(t.merchant)) { LongArray(lookbackMonths) }[i] += t.amountPaise
        }

        val byCategory = thisMonth.groupBy { budgetCategory(it.category) }
        val spentByCategory = byCategory.mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        val overruns = budgets.mapNotNull { (category, budget) ->
            val spent = spentByCategory[category] ?: 0
            if (budget > 0 && spent > budget) Overrun(category, spent, budget) else null
        }.sortedByDescending { it.overByPaise }

        val allCategories = spentByCategory.keys + catHistory.keys
        val changes = allCategories.map { c ->
            CategoryChange(c, spentByCategory[c] ?: 0, median(catHistory[c] ?: LongArray(lookbackMonths)))
        }
        val rises = changes.filter { it.changePaise >= minRisePaise }
            .sortedByDescending { it.changePaise }
            .take(maxRises)
            .map { it.copy(merchants = merchantRises(byCategory[it.category].orEmpty(), merchantHistory)) }
        val savings = changes.filter { -it.changePaise >= minRisePaise }
            .sortedBy { it.changePaise }
            .take(maxSavings)

        val oneOffs = thisMonth
            .filter { it.amountPaise >= oneOffPaise && merchantKey(it.merchant).let { k -> k != UNKNOWN_KEY && (merchantHistory[k]?.all { v -> v == 0L } ?: true) } }
            .sortedByDescending { it.amountPaise }
            .take(maxOneOffs)
            .map { OneOff(displayName(it.merchant), budgetCategory(it.category), it.amountPaise, it.time.atZone(zone).toLocalDate()) }

        return MonthReport(
            month = month,
            isComplete = isComplete,
            throughDay = throughDay,
            totalPaise = thisMonth.sumOf { it.amountPaise },
            typicalTotalPaise = median(earlierTotals),
            budgetTotalPaise = budgets.values.filter { it > 0 }.sum(),
            overruns = overruns,
            rises = rises,
            savings = savings,
            oneOffs = oneOffs,
            historyMonths = earlierTotals.count { it > 0 },
        )
    }

    private fun merchantRises(spends: List<Transaction>, history: Map<String, LongArray>): List<MerchantRise> =
        spends.groupBy { merchantKey(it.merchant) }.map { (key, list) ->
            MerchantRise(
                merchant = displayName(list.groupingBy { it.merchant?.trim().orEmpty() }.eachCount().maxBy { it.value }.key),
                spentPaise = list.sumOf { it.amountPaise },
                typicalPaise = median(history[key] ?: LongArray(lookbackMonths)),
                count = list.size,
            )
        }.filter { it.risePaise > 0 }.sortedByDescending { it.risePaise }.take(maxMerchants)

    private fun median(values: LongArray): Long {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private companion object {
        const val UNKNOWN_KEY = ""
        fun merchantKey(raw: String?): String = raw?.trim()?.lowercase()?.replace(Regex("\\s+"), " ").orEmpty()
        fun displayName(raw: String?): String = raw?.trim()?.ifEmpty { null } ?: UNKNOWN_MERCHANT
    }
}
