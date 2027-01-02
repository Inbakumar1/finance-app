package com.inbakumar.finance.core.cards

import com.inbakumar.finance.core.model.Money
import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.CardRules
import com.inbakumar.finance.core.rewards.RewardEngine
import com.inbakumar.finance.core.rewards.RewardRuleBook
import com.inbakumar.finance.core.rewards.Spend
import java.time.LocalDate
import kotlin.math.abs

/**
 * 1.4.0 (C4, C5, G19): what looks wrong on a card statement. Every finding says why, how sure it
 * is, and, when the bank should fix it, the words Don can send. Nothing here contacts the bank.
 */
object CardChecks {
    enum class Level { ACT, CHECK, INFO }

    data class Finding(val key: String, val level: Level, val title: String, val detail: String, val amountPaise: Long = 0, val wordsToBank: String? = null)

    private fun rupees(p: Long) = Money.format(p)

    /**
     * [previous] is the card's last statement, when Aagaaru has it, for the paid-in-full and on-time
     * checks. [yearSpendPaise] is what Aagaaru counted on this card in the last 12 months, for the fee waiver.
     */
    fun charges(s: CardStatement, previous: CardStatement?, rules: CardRules?, yearSpendPaise: Long?): List<Finding> {
        val out = ArrayList<Finding>()
        val card = s.last4?.let { "card ending $it" } ?: "my card"
        val on = { d: LocalDate -> CardStatementReader.dayFormat.format(d) }

        // Annual fee when the waiver spend was met.
        val fee = s.charges.filter { it.kind == CardStatement.Kind.ANNUAL_FEE }
        val waiver = rules?.feeWaiverSpendRupees
        if (fee.isNotEmpty() && waiver != null && yearSpendPaise != null && yearSpendPaise >= waiver * 100L) {
            val total = fee.sumOf { it.amountPaise }
            out += Finding(
                "fee-waiver", Level.ACT, "Annual fee of ${rupees(total)} though the waiver spend was met",
                "Aagaaru counted ${rupees(yearSpendPaise)} on this card in the last 12 months; the waiver needs ₹%,d.".format(waiver),
                total,
                "Hello, an annual fee of ${rupees(total)} was charged on ${on(fee.first().date)} on my $card. My spend in the card year was above the ₹%,d needed for the fee waiver. Please reverse the fee and the GST on it.".format(waiver),
            )
        }

        // Interest or late fee after a bill paid on time.
        val prevDue = previous?.dueDate
        val prevTotal = previous?.totalDuePaise
        val prevMin = previous?.minimumDuePaise
        val paidByDue = if (prevDue != null) s.payments.filter { !it.date.isAfter(prevDue) }.sumOf { it.amountPaise } else null
        val interest = s.charges.filter { it.kind == CardStatement.Kind.INTEREST }
        if (interest.isNotEmpty() && paidByDue != null && prevTotal != null && paidByDue >= prevTotal) {
            val total = interest.sumOf { it.amountPaise }
            out += Finding(
                "interest-paid-in-full", Level.ACT, "Interest of ${rupees(total)} though the last bill was paid in full on time",
                "${rupees(paidByDue)} was paid by ${on(prevDue!!)} against a bill of ${rupees(prevTotal)}.", total,
                "Hello, interest of ${rupees(total)} was charged on my $card, but I paid the full ${rupees(prevTotal)} due by ${on(prevDue)}. Please reverse the interest and the GST on it.",
            )
        }
        val late = s.charges.filter { it.kind == CardStatement.Kind.LATE_FEE }
        if (late.isNotEmpty() && paidByDue != null && prevMin != null && paidByDue >= prevMin) {
            val total = late.sumOf { it.amountPaise }
            out += Finding(
                "late-fee-on-time", Level.ACT, "Late fee of ${rupees(total)} though at least the minimum was paid on time",
                "${rupees(paidByDue)} was paid by ${on(prevDue!!)}; the minimum due was ${rupees(prevMin)}.", total,
                "Hello, a late payment fee of ${rupees(total)} was charged on my $card, but I paid ${rupees(paidByDue)} by the due date ${on(prevDue)}. Please reverse the fee and the GST on it.",
            )
        }

        // G19: last bill paid late or short.
        if (prevDue != null && prevTotal != null && paidByDue != null && paidByDue < prevTotal) {
            val short = prevTotal - paidByDue
            val after = s.payments.filter { it.date.isAfter(prevDue) }
            out += Finding(
                "paid-short", if (prevMin != null && paidByDue < prevMin) Level.ACT else Level.CHECK,
                if (after.isNotEmpty()) "Last bill paid late: ${rupees(short)} came after ${on(prevDue)}" else "Last bill paid short by ${rupees(short)}",
                "Interest runs on the whole bill when it isn't paid in full by the due date, so a short or late payment costs more than the gap.",
                short,
            )
        }

        // GST should be 18% of the fees and interest on this statement.
        val taxable = s.charges.filter { it.kind != CardStatement.Kind.GST && it.kind != CardStatement.Kind.EMI }.sumOf { it.amountPaise }
        val gst = s.charges.filter { it.kind == CardStatement.Kind.GST }.sumOf { it.amountPaise }
        if (gst > 0 && gst > taxable * 18 / 100 + 200) {
            out += Finding(
                "gst-high", Level.CHECK, "GST of ${rupees(gst)} is more than 18% of the fees shown",
                "The fees and interest on this statement come to ${rupees(taxable)}, so GST should be about ${rupees(taxable * 18 / 100)}. The rest may be GST on a fee from an earlier statement.",
                gst - taxable * 18 / 100,
            )
        }

        val forex = s.charges.filter { it.kind == CardStatement.Kind.FOREX }.sumOf { it.amountPaise }
        if (forex > 0) out += Finding("forex", Level.INFO, "Foreign currency fees: ${rupees(forex)}", "A card with a lower markup would save most of this on foreign spends.", forex)

        val surcharge = s.charges.filter { it.kind == CardStatement.Kind.FUEL_SURCHARGE }.sumOf { it.amountPaise }
        val surchargeBack = s.lines.filter { it.credit && it.text.lowercase().contains("surcharge") }.sumOf { it.amountPaise }
        if (surcharge > 0 && surchargeBack < surcharge) {
            out += Finding(
                "fuel-surcharge", Level.CHECK, "Fuel surcharge of ${rupees(surcharge - surchargeBack)} not given back",
                "Most cards waive the 1% fuel surcharge within a monthly limit; the waiver may come on the next statement.", surcharge - surchargeBack,
            )
        }
        val other = s.charges.filter { it.kind in setOf(CardStatement.Kind.OTHER_FEE, CardStatement.Kind.CASH_FEE, CardStatement.Kind.JOINING_FEE) }
        if (other.isNotEmpty()) out += Finding(
            "other-fees", Level.CHECK, "Other fees: ${rupees(other.sumOf { it.amountPaise })}",
            other.joinToString("; ") { it.text.take(40) + " " + rupees(it.amountPaise) }, other.sumOf { it.amountPaise },
        )
        return out
    }

    /** C5: points on the statement against Aagaaru's estimate for the same purchases. */
    fun rewards(s: CardStatement, rules: CardRules?, profileFlags: Set<String> = emptySet(), previousGapTooBig: Boolean = false): Finding? {
        val earned = s.points?.earned ?: return null
        rules ?: return null
        val spends = s.purchases.mapIndexed { i, l -> BestCard.spendOf("s$i", l.amountPaise, l.text, null) }
        val est = RewardEngine(profileFlags).estimateCycle(rules, spends)
        val want = est.totalUnits
        if (want <= 0.0) return null
        val gap = (earned - want) / want
        if (abs(gap) <= 0.10) return Finding("rewards-ok", Level.INFO, "Rewards match: $earned ${rules.unitName}", "Aagaaru expected about ${want.toLong()}.")
        val excluded = est.perSpend.count { it.excluded }
        val cause = when {
            previousGapTooBig -> "Two statements in a row differ from the estimate, so this card's reward rules are likely out of date."
            gap < 0 && excluded > 0 -> "$excluded purchases fall in categories this card leaves out; check whether the rest earned."
            gap < 0 && rules.caps.isNotEmpty() -> "A monthly cap may have been reached."
            gap < 0 -> "Fewer points than the card's public rules give. The bank may have changed its rules, or some shops were coded differently."
            else -> "More points than expected: a bonus offer or a milestone may have been credited."
        }
        return Finding(
            "rewards-gap", if (gap < 0) Level.CHECK else Level.INFO,
            "Rewards: $earned ${rules.unitName} against about ${want.toLong()} expected", cause,
            Math.round(abs(earned - want) * rules.unitValueRupees * 100),
            if (gap < -0.10 && !previousGapTooBig) "Hello, my statement for my card ending ${s.last4 ?: ""} shows $earned ${rules.unitName} earned, but the purchases on it should earn about ${want.toLong()} under your published reward rules. Please check and credit the difference." else null,
        )
    }

    /** C7 and G6: spends where another of Don's cards would have earned more, and by how much. */
    data class Missed(val label: String, val bestCard: String, val missedPaise: Long, val count: Int)
    data class LookBack(val missedPaise: Long, val byPlace: List<Missed>, val noCardEarns: List<String>)

    fun lookBack(book: RewardRuleBook, spends: List<Pair<Spend, String?>>, profileFlags: Set<String> = emptySet()): LookBack {
        val engine = RewardEngine(profileFlags)
        val cards = book.cards.filter { it.variantConfirmed || it.confidence != com.inbakumar.finance.core.rewards.Confidence.LOW }
        if (cards.isEmpty()) return LookBack(0, emptyList(), emptyList())
        fun value(card: CardRules, s: Spend): Long {
            val e = engine.estimateCycle(card.copy(caps = card.caps.filter { it.relativeToRule == null }), listOf(s)).perSpend.first()
            return Math.round(e.units * card.unitValueRupees * 100)
        }
        val missed = HashMap<Pair<String, String>, Pair<Long, Int>>()
        val nothing = HashSet<String>()
        var total = 0L
        for ((s, used) in spends) {
            val values = cards.associateWith { value(it, s) }
            val best = values.maxByOrNull { it.value } ?: continue
            if (best.value <= 0) { nothing += label(s); continue }
            val got = used?.let { id -> values.entries.firstOrNull { it.key.id == id }?.value } ?: 0L
            val gap = best.value - got
            if (gap > 0 && best.key.id != used) {
                total += gap
                val key = label(s) to best.key.name
                val old = missed[key] ?: (0L to 0)
                missed[key] = (old.first + gap) to (old.second + 1)
            }
        }
        val list = missed.map { (k, v) -> Missed(k.first, k.second, v.first, v.second) }.sortedByDescending { it.missedPaise }
        return LookBack(total, list, nothing.sorted())
    }

    private fun label(s: Spend): String = s.merchantGroup?.let { g -> BestCard.places.firstOrNull { it.merchantGroup == g }?.label }
        ?: BestCard.places.firstOrNull { it.category == s.category && it.merchantGroup == null && s.category != "OTHER" }?.label
        ?: when (s.channel) {
            com.inbakumar.finance.core.rewards.Channel.ONLINE -> "Other online shops"
            com.inbakumar.finance.core.rewards.Channel.UPI -> "UPI at shops"
            else -> "Other shops in person"
        }

    /** G10: a card's yearly value against its fee. */
    enum class Verdict { KEEP, REVIEW, CLOSE }
    data class CardValue(val card: CardRules, val benefitPaise: Long, val feePaise: Long, val verdict: Verdict, val why: String)

    fun value(card: CardRules, yearSpends: List<Spend>, profileFlags: Set<String> = emptySet()): CardValue {
        val engine = RewardEngine(profileFlags)
        // Milestones are per cycle, so the year is counted as twelve equal months.
        val perMonth = yearSpends.chunked(maxOf(1, (yearSpends.size + 11) / 12))
        val benefit = perMonth.sumOf { engine.estimateCycle(card, it).totalValuePaise }
        val spent = yearSpends.sumOf { it.amountPaise }
        val waived = card.feeWaiverSpendRupees?.let { spent >= it * 100L } ?: false
        val fee = if (waived) 0L else (card.annualFeeRupees ?: 0) * 118L
        val net = benefit - fee
        val (verdict, why) = when {
            fee == 0L && benefit > 0 -> Verdict.KEEP to (if (waived) "The fee is waived by your spend, and it earns ${rupees(benefit)} a year." else "No fee, and it earns ${rupees(benefit)} a year.")
            fee == 0L -> Verdict.REVIEW to "No fee, but almost nothing lands on it. Keep it only for its credit limit or a benefit you use."
            net >= fee / 2 -> Verdict.KEEP to "It earns ${rupees(benefit)} against a fee of ${rupees(fee)} with GST."
            net >= 0 -> Verdict.REVIEW to "It earns ${rupees(benefit)}, only a little over its fee of ${rupees(fee)}. Moving more spend to it, or asking for a waiver, changes that."
            else -> Verdict.CLOSE to "It earns ${rupees(benefit)} but costs ${rupees(fee)} a year. Ask for a fee waiver first; close it if the bank says no."
        }
        return CardValue(card, benefit, fee, verdict, why)
    }

    /** G11: the best card for each kind of place, in one list to check at the counter. */
    fun cheatSheet(book: RewardRuleBook, profileFlags: Set<String> = emptySet()): List<Pair<String, String>> =
        BestCard.places.mapNotNull { p ->
            val pick = BestCard.rank(book, p, 100_000, profileFlags).firstOrNull { it.valuePaise > 0 && it.card.variantConfirmed } ?: return@mapNotNull null
            p.label to "${pick.card.name} (about ${"%.1f".format(pick.valuePaise / 1000.0)}%)"
        }
}
