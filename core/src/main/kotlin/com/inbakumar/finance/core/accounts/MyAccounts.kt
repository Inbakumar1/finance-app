package com.inbakumar.finance.core.accounts

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** What kind of account (#117). Guessed from SMS, and Don can change it. */
enum class AccountKind(val label: String) {
    SAVINGS("Savings"), CURRENT("Current"), CARD("Credit card"), CASH("Cash"), WALLET("Wallet"), LOAN("Loan");

    val isOwnMoney: Boolean get() = this == SAVINGS || this == CURRENT || this == CASH || this == WALLET

    companion object {
        fun of(name: String?): AccountKind? = entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

/**
 * An account Don added or set up himself (#115 to #117): its name and kind, and the figures no
 * SMS gives (opening amount for cash, card limit, due day, and the bank's balance SMS). Kept in a
 * sealed file on the phone, never in the repo.
 */
@Serializable
data class MyAccount(
    val id: String,
    val name: String,
    val kind: String = AccountKind.SAVINGS.name,
    val bank: String? = null,
    val last4: String? = null,
    /** For cash and wallets: the amount Don counted, and when. Later spends and withdrawals move it. */
    val openingPaise: Long? = null,
    val openingAtMillis: Long? = null,
    val limitPaise: Long? = null,
    val dueDay: Int? = null,
    /** The bank's number and words for a balance SMS, typed by Don from the bank's own page (#113). */
    val balanceSmsTo: String? = null,
    val balanceSmsText: String? = null,
    /** P19 (1.2.0): whose account it is. */
    val owner: com.inbakumar.finance.core.wealth.Owner = com.inbakumar.finance.core.wealth.Owner.YOU,
) {
    val accountKind: AccountKind get() = AccountKind.of(kind) ?: AccountKind.SAVINGS
}

@Serializable
data class MyAccounts(
    val accounts: List<MyAccount> = emptyList(),
    /**
     * 1.1.1 (R5): debit cards seen in SMS with a balance, by their last digits, to the last digits of the
     * account behind them, [OWN_ACCOUNT] when Don said the card is its own account, or "" until he says.
     */
    val debitCards: Map<String, String> = emptyMap(),
) {
    /** A debit card's balance SMS: noted once so Aagaaru can ask which account it is on. */
    fun seenDebitCard(last4: String): MyAccounts =
        if (debitCards.keys.any { sameDigits(it, last4) }) this else copy(debitCards = debitCards + (last4 to ""))

    fun linkDebitCard(card: String, account: String): MyAccounts = copy(debitCards = debitCards + (card to account))

    /** The account a debit card's balance belongs to: its own digits when linked, else null. */
    fun accountForCard(last4: String?): String? =
        debitCards.entries.firstOrNull { (card, acct) -> acct.isNotEmpty() && acct != OWN_ACCOUNT && sameDigits(card, last4) }?.value

    /**
     * The balances that make up net worth, from (last digits, bank, balance) readings: a debit card linked to
     * an account is left out, its balance already being the account's; one not yet answered is left out when
     * its bank has another account with a balance, as it is most likely that account seen through its card.
     */
    fun netWorthBalances(readings: List<Triple<String, String?, Long>>): List<Long> = readings.filter { (last4, bank, _) ->
        val card = debitCards.entries.firstOrNull { sameDigits(it.key, last4) } ?: return@filter true
        when (card.value) {
            OWN_ACCOUNT -> true
            "" -> readings.none { (other, otherBank, _) ->
                !sameDigits(other, last4) && otherBank != null && otherBank.equals(bank, ignoreCase = true) &&
                    debitCards.keys.none { sameDigits(it, other) }
            }
            else -> false
        }
    }.map { it.third }

    /** The account Don set up for this bank and last 4 digits, if any. */
    fun find(bank: String?, last4: String?): MyAccount? {
        val l4 = last4?.takeLast(4)
        return accounts.firstOrNull { l4 != null && it.last4?.takeLast(4) == l4 }
            ?: accounts.firstOrNull { l4 != null && sameDigits(it.last4, l4) }
            ?: accounts.firstOrNull { l4 == null && it.last4 == null && it.bank != null && it.bank.equals(bank?.trim(), ignoreCase = true) }
    }

    fun put(a: MyAccount): MyAccounts = copy(accounts = accounts.filterNot { it.id == a.id } + a)
    fun remove(id: String): MyAccounts = copy(accounts = accounts.filterNot { it.id == id })

    companion object {
        /**
         * 1.1: some banks show 3 digits of an account (a loan as XX817) and others 4; 3 digits match
         * the last 3 of 4.
         */
        fun sameDigits(a: String?, b: String?): Boolean {
            val x = a?.filter { it.isDigit() }?.takeLast(4).orEmpty()
            val y = b?.filter { it.isDigit() }?.takeLast(4).orEmpty()
            if (x.length < 3 || y.length < 3) return false
            return x == y || (minOf(x.length, y.length) == 3 && x.takeLast(3) == y.takeLast(3))
        }

        const val CASH_ID = "cash"
        /** R5: Don said this debit card's balance is its own account's. */
        const val OWN_ACCOUNT = "own"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
        fun fromJson(text: String?): MyAccounts =
            text?.let { runCatching { json.decodeFromString<MyAccounts>(it) }.getOrNull() } ?: MyAccounts()
        fun toJson(a: MyAccounts): String = json.encodeToString(a)

        /** A kind for an account seen only in SMS: a card when the bank or a limit says so. */
        fun guessKind(bank: String?, looksLikeCard: Boolean): AccountKind = when {
            bank.equals("Cash", ignoreCase = true) -> AccountKind.CASH
            looksLikeCard -> AccountKind.CARD
            else -> AccountKind.SAVINGS
        }
    }
}

/**
 * #116: the cash wallet. Don counts his cash once; ATM withdrawals after that add to it and cash
 * spends take from it.
 */
object CashWallet {
    fun balance(openingPaise: Long, withdrawnSincePaise: Long, spentSincePaise: Long): Long =
        openingPaise + withdrawnSincePaise - spentSincePaise
}
