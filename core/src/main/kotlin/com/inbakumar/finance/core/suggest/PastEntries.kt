package com.inbakumar.finance.core.suggest

/**
 * #107: earlier entries that match what Don is typing in Add transaction, so one tap fills the
 * category, the account and the last amount. Newest first, one per shop name.
 */
object PastEntries {
    data class Entry(
        val name: String,
        val category: String?,
        val bank: String?,
        val last4: String?,
        val amountPaise: Long,
        val timeMillis: Long,
    )

    fun matching(past: List<Entry>, typed: String, limit: Int = 4): List<Entry> {
        val q = typed.trim().lowercase()
        if (q.length < 2) return emptyList()
        return past.asSequence()
            .filter { it.name.isNotBlank() }
            .sortedByDescending { it.timeMillis }
            .filter { e ->
                val n = e.name.lowercase()
                n.startsWith(q) || n.split(' ', '-', '.', '/').any { it.startsWith(q) } || (q.length >= 3 && n.contains(q))
            }
            .distinctBy { it.name.trim().lowercase() }
            // An exact match of what's already typed adds nothing.
            .filterNot { it.name.trim().equals(typed.trim(), ignoreCase = true) && it.category == null }
            .take(limit)
            .toList()
    }
}
