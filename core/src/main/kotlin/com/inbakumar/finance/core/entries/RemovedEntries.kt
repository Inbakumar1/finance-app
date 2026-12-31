package com.inbakumar.finance.core.entries

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * 1.1.1 (T4, T5): entries Don removed, whatever added them (an SMS, the email file or a backup import).
 * Each is kept whole, so Undo puts it back as it was, and remembered, so a fresh SMS read, the email
 * file or the next backup import never brings the same money back. Kept sealed on the phone.
 */
object RemovedEntries {
    @Serializable
    data class Entry(
        /** The entry's key by what it is (time, amount, type, bank, digits, shop, reference). */
        val key: String,
        val timeMillis: Long,
        val amountPaise: Long,
        val currency: String = "INR",
        val kind: String,
        val rawType: String,
        val bank: String? = null,
        val accountLast4: String? = null,
        val merchant: String? = null,
        val note: String? = null,
        val category: String? = null,
        val referenceNo: String? = null,
        val fromSms: Boolean = false,
        val origin: String,
        val regularityOwn: String? = null,
        val removedAtMillis: Long,
        /** T4: the entry was "not a transaction", and messages worded like its SMS are skipped from now on. */
        val skipWords: List<String>? = null,
        val skipBank: String? = null,
    )

    /** How close in time another copy of the same money can be: the app's duplicate window. */
    const val WINDOW_MILLIS = 10L * 60_000L

    /** At most this many are kept; the oldest go first. */
    const val MAX = 500

    fun with(list: List<Entry>, e: Entry): List<Entry> = (list.filterNot { it.key == e.key } + e).takeLast(MAX)

    fun without(list: List<Entry>, key: String): List<Entry> = list.filterNot { it.key == key }

    /**
     * True when [list] holds a removed entry that is the same money as this one: the same key, or the
     * same amount within [WINDOW_MILLIS] with digits that don't differ, so its email or SMS copy stays out too.
     */
    fun covers(list: List<Entry>, key: String?, amountPaise: Long, timeMillis: Long, last4: String?): Boolean = list.any { e ->
        (key != null && e.key == key) ||
            (e.amountPaise == amountPaise && abs(e.timeMillis - timeMillis) <= WINDOW_MILLIS &&
                (e.accountLast4 == null || last4 == null || e.accountLast4.takeLast(3) == last4.takeLast(3)))
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    fun fromJson(text: String?): List<Entry> = text?.let { runCatching { json.decodeFromString<List<Entry>>(it) }.getOrNull() } ?: emptyList()
    fun toJson(list: List<Entry>): String = json.encodeToString(list)
}
