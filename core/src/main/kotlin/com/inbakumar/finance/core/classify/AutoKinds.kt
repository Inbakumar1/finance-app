package com.inbakumar.finance.core.classify

import com.inbakumar.finance.core.model.TxnKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * P8 and P16a (1.1): which entries are not spends at all, worked out from Don's own setup.
 *
 * - A debit on an account Don marked as a loan is a loan repayment (Loan EMI).
 * - The same EMI seen leaving his savings account (an auto-debit within 3 days, same amount, worded
 *   as an EMI, loan or mandate, or with no shop) is money moved between his own accounts, so the EMI
 *   counts once.
 * - A debit to a fund house, broker, PPF or NPS is money invested.
 *
 * Every change keeps the entry's kind before it, so turning a loan back into a savings account, or a
 * rule no longer fitting, puts the entry back. Entries Don changed himself are never touched.
 */
object AutoKinds {
    data class Row(
        val id: Long,
        /** A key for the entry that does not change with its kind and survives a backup restore. */
        val key: String,
        val kind: String,
        val amountPaise: Long,
        val timeMillis: Long,
        val last4: String?,
        val merchant: String?,
        val note: String?,
    )

    data class Change(val id: Long, val key: String, val from: String, val to: String)

    /** What the rules changed, and the entries Don changed himself. Kept sealed on the phone. */
    @Serializable
    data class State(
        /** Entry key to its kind before the rule changed it. */
        val originals: Map<String, String> = emptyMap(),
        /** Entries Don set the kind of himself: rules leave them alone. */
        val locked: Set<String> = emptySet(),
    ) {
        companion object {
            private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
            fun fromJson(text: String?): State = text?.let { runCatching { json.decodeFromString<State>(it) }.getOrNull() } ?: State()
            fun toJson(s: State): String = json.encodeToString(s)
        }
    }

    const val WINDOW_MILLIS = 3L * 86_400_000L
    private val EXPENSE = TxnKind.EXPENSE.name
    private val LOAN = TxnKind.LOAN_EMI.name
    private val INVESTED = TxnKind.INVESTED.name
    private val TRANSFER = TxnKind.TRANSFER.name
    private val emiWords = Regex("\\b(emi|loan|ach|nach|ecs|mandate|si)\\b")

    /** Digits only; "XX321" and "321" give "321". */
    private fun digits(s: String?): String? = s?.filter { it.isDigit() }?.takeLast(4)?.ifEmpty { null }

    /** True when an entry's account digits are one of the loan accounts' (3 digits match the last 3 of 4). */
    fun onLoan(last4: String?, loans: Collection<String>): Boolean {
        val d = digits(last4) ?: return false
        return loans.mapNotNull { digits(it) }.any { l -> l == d || (minOf(l.length, d.length) == 3 && l.takeLast(3) == d.takeLast(3)) }
    }

    /**
     * The changes to make now. [rows] are counted entries (expenses plus the kinds the rules made),
     * [loans] the digits of accounts Don marked as loans.
     */
    fun plan(rows: List<Row>, loans: Collection<String>, state: State): List<Change> {
        val target = HashMap<Long, String>()
        val free = rows.filter { it.key !in state.locked }
        // What each entry would be before any rule: its recorded original, else its kind.
        fun base(r: Row) = state.originals[r.key] ?: r.kind
        for (r in free) {
            if (base(r) != EXPENSE) continue
            when {
                onLoan(r.last4, loans) -> target[r.id] = LOAN
                InvestmentRule.isInvestment(r.merchant, r.note) -> target[r.id] = INVESTED
            }
        }
        // The savings-side copy of each EMI becomes a transfer, one copy per EMI. 1.1.1 (R4): the bank SMS
        // may already have read an EMI as one, on the loan account or the savings side.
        val taken = HashSet<Long>()
        val emis = free.filter { target[it.id] == LOAN || (base(it) == LOAN && onLoan(it.last4, loans)) }
        for (emi in emis.sortedBy { it.timeMillis }) {
            val copy = free.filter { c ->
                c.id != emi.id && c.id !in taken && target[c.id] == null && (base(c) == EXPENSE || base(c) == LOAN) &&
                    c.amountPaise == emi.amountPaise && abs(c.timeMillis - emi.timeMillis) <= WINDOW_MILLIS &&
                    !onLoan(c.last4, loans) && digits(c.last4) != null &&
                    (base(c) == LOAN || c.merchant.isNullOrBlank() || emiWords.containsMatchIn(listOfNotNull(c.merchant, c.note).joinToString(" ").lowercase()))
            }.minByOrNull { abs(it.timeMillis - emi.timeMillis) } ?: continue
            taken += copy.id
            target[copy.id] = TRANSFER
        }
        val changes = ArrayList<Change>()
        for (r in free) {
            val want = target[r.id] ?: state.originals[r.key]?.takeIf { r.kind in setOf(LOAN, INVESTED, TRANSFER) } ?: continue
            if (want != r.kind) changes += Change(r.id, r.key, r.kind, want)
        }
        return changes
    }

    /** The state after [changes]: a change back to an entry's original forgets it; others remember the original. */
    fun after(state: State, changes: List<Change>): State {
        val originals = state.originals.toMutableMap()
        for (c in changes) {
            val original = originals[c.key] ?: c.from
            if (c.to == original) originals.remove(c.key) else originals[c.key] = original
        }
        return state.copy(originals = originals)
    }
}
