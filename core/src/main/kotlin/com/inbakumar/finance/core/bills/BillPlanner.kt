package com.inbakumar.finance.core.bills

import com.inbakumar.finance.core.model.BillNotice
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** A bill that comes back on a schedule, worked out from past notices. */
data class RecurringBill(
    /** Stable across imports: bill type, bank and last 4 digits. */
    val key: String,
    val name: String,
    val billType: String,
    val accountLast4: String?,
    val intervalMonths: Int,
    val dueDay: Int,
    /** The next due date to remind about. Can be in the past when the last bill isn't marked paid. */
    val nextDue: LocalDate,
    /** Amount of the most recent notice; the next bill can differ. */
    val lastAmountPaise: Long,
    val lastDue: LocalDate,
    val lastPaid: Boolean,
    /** How many separate due dates were seen. */
    val cycles: Int,
)

/**
 * Finds recurring bills in the backup file's bill notices.
 *
 * Notices are grouped by bill type, bank and last 4 digits, and repeats for one due date are merged.
 * A group needs [minCycles] due dates and a last due date within [activeDays] of today, so closed
 * cards and one-off bills drop out. The gap between bills is the median gap in months (1 for
 * monthly, 3 quarterly, 12 yearly). If the last bill isn't paid, it stays the one to remind about,
 * even past its date; otherwise the next one is projected from it.
 */
class BillPlanner(
    private val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
    private val minCycles: Int = 2,
    private val activeDays: Long = 120,
    /** An unpaid bill further overdue than this is treated as settled elsewhere and the next one is shown. */
    private val staleOverdueDays: Long = 45,
) {
    fun plan(notices: List<BillNotice>, today: LocalDate): List<RecurringBill> =
        notices.filter { it.due != null && it.amountPaise > 0 }
            .groupBy { keyOf(it) }
            .mapNotNull { (key, group) -> planOne(key, group, today) }
            .sortedBy { it.nextDue }

    private fun planOne(key: String, group: List<BillNotice>, today: LocalDate): RecurringBill? {
        // One entry per due date: the highest amount, paid if any notice for it says so.
        val byDue = group.groupBy { it.due!!.atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.maxOf { it.amountPaise } to list.any { it.isPaid } }
            .toSortedMap()
        if (byDue.size < minCycles) return null
        val lastDue = byDue.lastKey()
        if (ChronoUnit.DAYS.between(lastDue, today) > activeDays) return null
        val (lastAmount, lastPaid) = byDue.getValue(lastDue)

        val dues = byDue.keys.toList()
        val gaps = dues.zipWithNext { a, b -> monthsBetween(a, b) }.filter { it > 0 }
        val interval = (if (gaps.isEmpty()) 1 else median(gaps)).coerceIn(1, 12)

        val nextDue = if (!lastPaid && ChronoUnit.DAYS.between(lastDue, today) <= staleOverdueDays) {
            lastDue
        } else {
            var d = advance(lastDue, interval, lastDue.dayOfMonth)
            while (d.isBefore(today)) d = advance(d, interval, lastDue.dayOfMonth)
            d
        }
        val sample = group.first()
        return RecurringBill(
            key = key,
            name = nameOf(sample),
            billType = sample.billType,
            accountLast4 = sample.accountLast4,
            intervalMonths = interval,
            dueDay = lastDue.dayOfMonth,
            nextDue = nextDue,
            lastAmountPaise = lastAmount,
            lastDue = lastDue,
            lastPaid = lastPaid,
            cycles = byDue.size,
        )
    }

    private fun monthsBetween(a: LocalDate, b: LocalDate): Int {
        // Card due dates drift by a few days, so round to the nearest month rather than counting whole months.
        val days = ChronoUnit.DAYS.between(a, b)
        return Math.round(days / 30.44).toInt()
    }

    private fun median(values: List<Int>): Int = values.sorted()[values.size / 2]

    companion object {
        fun keyOf(n: BillNotice): String =
            listOf(n.billType.trim().uppercase(), n.bank?.trim()?.uppercase().orEmpty(), n.accountLast4.orEmpty()).joinToString("|")

        /** The due date [months] after [from], on [dueDay] or the month's last day if shorter. */
        fun advance(from: LocalDate, months: Int, dueDay: Int): LocalDate {
            val ym = java.time.YearMonth.from(from).plusMonths(months.toLong())
            return ym.atDay(minOf(dueDay, ym.lengthOfMonth()))
        }

        fun nameOf(n: BillNotice): String {
            val label = when (n.billType.trim().uppercase()) {
                "CREDIT CARD" -> "card bill"
                "MOBILE BILL" -> "mobile bill"
                "DTH BILL" -> "DTH bill"
                "EMI" -> "EMI"
                "POLICY" -> "policy premium"
                "AUTOPAY" -> "autopay"
                "E-MANDATE" -> "e-mandate"
                "XSTREAM FIBRE", "FIBERNET BILL" -> "broadband bill"
                else -> n.billType.trim().lowercase().ifEmpty { "bill" }
            }
            val bank = n.bank?.trim()?.takeIf { it.isNotEmpty() && it.any(Char::isLetter) }
            val tail = n.accountLast4?.takeIf { it.length == 4 && it.all(Char::isDigit) }?.let { " ••$it" }.orEmpty()
            val name = (if (bank != null) "$bank $label" else label.replaceFirstChar { it.uppercase() }) + tail
            return name
        }
    }
}

/** P4 (1.1): reminder steps in days before the due date: 3 days before, and the due day itself. */
val BILL_REMINDER_DAYS = listOf(3, 0)

/**
 * The reminder step [today] falls in for a bill due on [due]: 3 or 0 (due day or overdue),
 * or null when it's more than 3 days away.
 */
fun billReminderStep(today: LocalDate, due: LocalDate): Int? {
    val days = ChronoUnit.DAYS.between(today, due)
    return BILL_REMINDER_DAYS.sorted().firstOrNull { days <= it }
}
