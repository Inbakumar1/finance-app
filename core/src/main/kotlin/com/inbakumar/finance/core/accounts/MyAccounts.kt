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
) {
    val accountKind: AccountKind get() = AccountKind.of(kind) ?: AccountKind.SAVINGS
}

@Serializable
data class MyAccounts(val accounts: List<MyAccount> = emptyList()) {
    /** The account Don set up for this bank and last 4 digits, if any. */
    fun find(bank: String?, last4: String?): MyAccount? {
        val l4 = last4?.takeLast(4)
        return accounts.firstOrNull { l4 != null && it.last4?.takeLast(4) == l4 }
            ?: accounts.firstOrNull { l4 != null && sameDigits(it.last4, l4) }
            ?: accounts.firstOrNull { l4 == null && it.last4 == null && it.bank != null && it.bank.equals(bank?.trim(), ignoreCase = true) }
    }

    fun put(a: MyAccount): MyAccounts = MyAccounts(accounts.filterNot { it.id == a.id } + a)
    fun remove(id: String): MyAccounts = MyAccounts(accounts.filterNot { it.id == id })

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
