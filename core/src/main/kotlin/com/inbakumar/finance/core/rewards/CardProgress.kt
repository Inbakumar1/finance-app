package com.inbakumar.finance.core.rewards

import java.time.LocalDate

/** How far one milestone is: spend so far this cycle against what it needs. */
data class MilestoneProgress(val id: String, val description: String, val doneRupees: Long, val needRupees: Int) {
    val reached: Boolean get() = doneRupees >= needRupees
}

/** A linked card's progress (sheet row 12): milestones this cycle and the fee waiver over the last year. */
data class CardProgress(
    val cardId: String,
    val cycleStart: LocalDate,
    val cycleSpendRupees: Long,
    val milestones: List<MilestoneProgress>,
    /** Spend in the last 12 months and the spend that waives the annual fee; null when the card has no waiver. */
    val feeWaiver: Pair<Long, Int>?,
)

/** Statement cycles and progress for cards linked to an account (sheet rows 11 and 12). */
object CardCycle {
    /**
     * First day of the cycle [today] falls in, when the statement is made on [statementDay]: the
     * day after the latest statement day. Null [statementDay] means calendar months.
     */
    fun start(today: LocalDate, statementDay: Int?): LocalDate {
        if (statementDay == null) return today.withDayOfMonth(1)
        val d = statementDay.coerceIn(1, 31)
        val thisMonth = today.withDayOfMonth(minOf(d, today.lengthOfMonth()))
        if (today.isAfter(thisMonth)) return thisMonth.plusDays(1)
        val prev = today.minusMonths(1)
        return prev.withDayOfMonth(minOf(d, prev.lengthOfMonth())).plusDays(1)
    }

    fun progress(card: CardRules, cycleStart: LocalDate, cycleSpends: List<Spend>, yearSpendPaise: Long): CardProgress {
        val milestones = card.milestones.map { m ->
            val done = cycleSpends.filter { it.category !in m.excludedCategories }.sumOf { it.amountPaise } / 100
            MilestoneProgress(m.id, m.description, done, m.spendRupees)
        }
        return CardProgress(
            cardId = card.id,
            cycleStart = cycleStart,
            cycleSpendRupees = cycleSpends.sumOf { it.amountPaise } / 100,
            milestones = milestones,
            feeWaiver = card.feeWaiverSpendRupees?.let { yearSpendPaise / 100 to it },
        )
    }
}
