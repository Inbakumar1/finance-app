package com.inbakumar.finance.core.health

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The balances and card limits bank SMS gave, kept on the phone for the balance check (T25).
 * Holds the last digits of each account or card, never more; [MAX_PER_ACCOUNT] newest readings each.
 */
object BalanceHistory {
    @Serializable
    data class Entry(
        /** Last 3 or 4 digits of the account or card. */
        val last4: String,
        val atMillis: Long,
        val balancePaise: Long? = null,
        val limitPaise: Long? = null,
    )

    const val MAX_PER_ACCOUNT = 200

    /** [entries] with [add] in place: one reading per account and moment, the newest [MAX_PER_ACCOUNT] each. */
    fun with(entries: List<Entry>, add: Entry): List<Entry> =
        (entries.filterNot { it.last4 == add.last4 && it.atMillis == add.atMillis } + add)
            .groupBy { it.last4 }
            .flatMap { (_, list) -> list.sortedBy { it.atMillis }.takeLast(MAX_PER_ACCOUNT) }

    private val json = Json { ignoreUnknownKeys = true }

    fun toJson(entries: List<Entry>): String = json.encodeToString(entries)

    fun fromJson(text: String): List<Entry> = runCatching { json.decodeFromString<List<Entry>>(text) }.getOrDefault(emptyList())
}
