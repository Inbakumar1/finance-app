package com.inbakumar.finance.core.health

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Change history (T13): what changed Don's entries, when and by whom (Don, or Aagaaru on its own),
 * so a surprise in a total can be traced. Kept on the phone, newest [MAX] changes.
 */
object ChangeLog {
    @Serializable
    data class Entry(
        val atMillis: Long,
        /** "you" for something Don did, "auto" for something Aagaaru did on its own. */
        val by: String,
        /** What happened, in a few words, with no amounts or names. */
        val what: String,
        /** How many entries it touched. */
        val count: Int = 1,
    )

    const val YOU = "you"
    const val AUTO = "auto"
    const val MAX = 2_000

    fun with(entries: List<Entry>, add: Entry): List<Entry> = (entries + add).sortedBy { it.atMillis }.takeLast(MAX)

    private val json = Json { ignoreUnknownKeys = true }

    fun toJson(entries: List<Entry>): String = json.encodeToString(entries)

    fun fromJson(text: String): List<Entry> = runCatching { json.decodeFromString<List<Entry>>(text) }.getOrDefault(emptyList())
}
