package com.inbakumar.finance.core.sms

import com.inbakumar.finance.core.model.TxnKind
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 1.1.1: the five money fixes, for entries already saved. The bank SMS behind each entry is read
 * again with the newer rules, and an entry Don hasn't touched is put right. Every fix is kept with
 * what the entry was before, so one tap undoes them all.
 */
object MoneyFixes {
    /** What one fix does to its entry. */
    enum class Action {
        /** R2, R4: a refund saved as a card bill payment, or a CRED, SIP, deposit or EMI saved as a spend. */
        SET_KIND,
        /** R1: a limit or balance read as the amount; the SMS gives the real amount. */
        SET_AMOUNT,
        /** R1: a spend in another currency saved in rupees: held out of totals until Don gives the rupee value. */
        HOLD_FOREIGN,
        /** R1: an SMS whose only rupee figure is a limit or balance: held out of totals, the SMS kept for Don. */
        HOLD,
        /** R3: a second bank SMS for the same amount, dropped as already held, added back for "Charged twice?". */
        ADD_BACK,
    }

    /** The entry an SMS added, as saved now. [touched]: Don edited it, or a rule or answer already set its type. */
    data class Saved(val txnId: Long, val kind: String, val amountPaise: Long, val touched: Boolean)

    @Serializable
    data class Fix(
        val smsId: Long,
        val txnId: Long,
        val action: Action,
        val fromKind: String,
        val toKind: String,
        val fromPaise: Long,
        val toPaise: Long,
        val fromCurrency: String = "INR",
        val toCurrency: String = "INR",
        val atMillis: Long = 0,
    )

    /** Every fix 1.1.1 made, and whether Don undid them. Kept sealed on the phone. */
    @Serializable
    data class Log(val fixes: List<Fix> = emptyList(), val undone: Boolean = false, val ran: Boolean = false) {
        companion object {
            private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
            fun fromJson(text: String?): Log = text?.let { runCatching { json.decodeFromString<Log>(it) }.getOrNull() } ?: Log()
            fun toJson(l: Log): String = json.encodeToString(l)
        }
    }

    private val E = TxnKind.EXPENSE.name
    private val CARD = TxnKind.CARD_PAYMENT.name

    /** Type changes a newer read may make: the five faults only, never any other. */
    private val allowed = setOf(
        CARD to TxnKind.REFUND.name, CARD to TxnKind.CASHBACK.name,
        E to CARD, E to TxnKind.INVESTED.name, E to TxnKind.LOAN_EMI.name,
    )

    /** The fix for one SMS that added [saved], read again as [now], or null when nothing needs fixing. */
    fun plan(smsId: Long, saved: Saved, now: SmsResult, atMillis: Long = 0): Fix? {
        if (saved.touched) return null
        val base = Fix(smsId, saved.txnId, Action.SET_KIND, saved.kind, saved.kind, saved.amountPaise, saved.amountPaise, atMillis = atMillis)
        return when (now) {
            is SmsResult.Money -> when {
                now.foreignCurrency != null ->
                    base.copy(action = Action.HOLD_FOREIGN, toKind = TxnKind.OTHER.name, toPaise = now.amountPaise, toCurrency = now.foreignCurrency)
                now.amountPaise != saved.amountPaise && (saved.amountPaise == now.availableLimitPaise || saved.amountPaise == now.balancePaise) ->
                    base.copy(action = Action.SET_AMOUNT, toPaise = now.amountPaise, toKind = fixedKind(saved.kind, now.kind) ?: saved.kind)
                else -> fixedKind(saved.kind, now.kind)?.let { base.copy(toKind = it) }
            }
            is SmsResult.NotUnderstood -> if (now.reason == ONLY_LIMIT) base.copy(action = Action.HOLD, toKind = TxnKind.OTHER.name) else null
            else -> null
        }
    }

    private fun fixedKind(saved: String, now: TxnKind): String? = now.name.takeIf { saved != it && (saved to it) in allowed }

    /** The reason [SmsParser] gives an SMS whose only rupee figure is a limit or balance. */
    const val ONLY_LIMIT = "only a balance or limit given"

    /**
     * R3: is a new bank SMS the same money as entries already held? An entry from a backup import, the
     * email file or typed by Don is the same money. Another bank SMS is a second payment unless its text
     * is the same, which is the bank sending one message twice; then the "Charged twice?" question asks.
     * [others] are the matching entries: their origin and, for SMS ones, that SMS's text when known.
     */
    fun sameMoney(others: List<Pair<String, String?>>, body: String): Boolean {
        val norm = body.replace(Regex("""\s+"""), " ").trim()
        return others.any { (origin, text) -> origin != "sms" || text?.replace(Regex("""\s+"""), " ")?.trim() == norm }
    }
}
