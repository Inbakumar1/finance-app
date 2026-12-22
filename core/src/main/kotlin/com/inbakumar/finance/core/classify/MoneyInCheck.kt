package com.inbakumar.finance.core.classify

/**
 * Finds entries counted as money in that are really money moving between Don's own accounts or a
 * card bill being paid (#100, 21 Dec 2026). Pure logic, so it is tested without a phone.
 *
 * Rules, in order:
 * 0. A credit filed under Transfer, or from a sender Don marked as his own money, is a transfer
 *    (#120, 22 Dec): the app often can't see the sending side, so pairing alone misses these.
 * 1. A credit to a card (its last digits are one of [cardLast4]) is a card bill payment.
 * 2. A credit of the same amount as a transfer out, within [pairWindowMillis] and on another
 *    account, is the other side of that transfer. Each transfer out pairs with one credit only,
 *    the closest in time.
 * 3. A credit of the same amount as a spend within [quickWindowMillis], where both sides are on
 *    Don's own accounts (accounts his bank SMS name) and the two accounts differ, is a transfer;
 *    the spend becomes a transfer too.
 */
object MoneyInCheck {
    data class Row(
        val id: Long,
        val timeMillis: Long,
        val amountPaise: Long,
        val kind: String,
        val accountLast4: String?,
        val category: String? = null,
        /** The sender's shop key (QuestionFinder.shopKey of the merchant), for [ownSenders]. */
        val senderKey: String? = null,
    )

    data class Change(val id: Long, val newKind: String, val reason: String)

    const val TWO_DAYS = 2L * 86_400_000L
    const val FIFTEEN_MINUTES = 15L * 60_000L

    fun check(
        rows: List<Row>,
        ownLast4: Set<String>,
        cardLast4: Set<String>,
        pairWindowMillis: Long = TWO_DAYS,
        quickWindowMillis: Long = FIFTEEN_MINUTES,
        ownSenders: Set<String> = emptySet(),
    ): List<Change> {
        val out = ArrayList<Change>()
        val credits = rows.filter { it.kind == "INCOME" }.sortedBy { it.timeMillis }
        val taken = HashSet<Long>()

        // 0. Filed under Transfer, or from a sender Don marked as his own money.
        for (c in credits) {
            val filed = c.category?.trim()?.equals("transfer", ignoreCase = true) == true ||
                c.category?.trim()?.lowercase()?.startsWith("self transfer") == true
            val own = c.senderKey != null && c.senderKey in ownSenders
            if (filed || own) {
                out += Change(c.id, "TRANSFER", if (own) "a sender you marked as your own money" else "filed under Transfer")
                taken += c.id
            }
        }

        // 1. Credits to a card.
        for (c in credits) {
            val last = c.accountLast4?.takeLast(4) ?: continue
            if (cardLast4.any { it.takeLast(4) == last }) {
                out += Change(c.id, "CARD_PAYMENT", "credit to a card")
                taken += c.id
            }
        }

        // 2. The other side of a transfer out.
        val transfersOut = rows.filter { it.kind == "TRANSFER" }.sortedBy { it.timeMillis }
        val pairedOut = HashSet<Long>()
        for (t in transfersOut) {
            val match = credits.asSequence()
                .filter { it.id !in taken && it.amountPaise == t.amountPaise }
                .filter { kotlin.math.abs(it.timeMillis - t.timeMillis) <= pairWindowMillis }
                .filter { differentAccounts(it.accountLast4, t.accountLast4) }
                .minByOrNull { kotlin.math.abs(it.timeMillis - t.timeMillis) }
                ?: continue
            out += Change(match.id, "TRANSFER", "other side of a transfer")
            taken += match.id
            pairedOut += t.id
        }

        // 3. A spend and a credit between two of Don's own accounts within minutes.
        val own = ownLast4.map { it.takeLast(4) }.toSet()
        val spends = rows.filter { it.kind == "EXPENSE" && it.accountLast4?.takeLast(4) in own }
        val usedSpends = HashSet<Long>()
        for (c in credits) {
            if (c.id in taken) continue
            val last = c.accountLast4?.takeLast(4) ?: continue
            if (last !in own) continue
            val s = spends.asSequence()
                .filter { it.id !in usedSpends && it.amountPaise == c.amountPaise }
                .filter { kotlin.math.abs(it.timeMillis - c.timeMillis) <= quickWindowMillis }
                .filter { differentAccounts(it.accountLast4, c.accountLast4) }
                .minByOrNull { kotlin.math.abs(it.timeMillis - c.timeMillis) }
                ?: continue
            out += Change(c.id, "TRANSFER", "same amount moved between your own accounts")
            out += Change(s.id, "TRANSFER", "same amount moved between your own accounts")
            taken += c.id
            usedSpends += s.id
        }
        return out
    }

    private fun differentAccounts(a: String?, b: String?): Boolean =
        a == null || b == null || a.takeLast(4) != b.takeLast(4)
}
