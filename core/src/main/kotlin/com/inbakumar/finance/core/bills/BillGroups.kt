package com.inbakumar.finance.core.bills

/**
 * P12 (1.1): one bill can reach the app from the backup, a statement SMS and an email, each naming it
 * differently ("ACME card bill", "Acme Bank card", "Acme Bank Card bill"). This groups the
 * copies so the Bills screen, alerts and totals show and count each bill once. Nothing is deleted.
 */
object BillGroups {
    data class Face(val id: Long, val name: String, val last4: String?, val dueEpochDay: Long, val amountPaise: Long?)

    /** The bank's first word, letters only, lower case: "Acme Bank card" and "ACME card bill" both give "acme". */
    fun bankKey(name: String): String =
        name.trim().split(Regex("\\s+")).firstOrNull().orEmpty().lowercase().filter { it.isLetter() }

    /** Digits only, last 4, so "••4242" and "4242" match; a 3-digit number stays as it is. */
    fun digits(last4: String?): String? = last4?.filter { it.isDigit() }?.takeLast(4)?.ifEmpty { null }

    /**
     * Same bill when the bank matches and the due date matches, and either both card digits match, or one
     * copy has no digits and the amounts match. Two cards of one bank with different digits never merge.
     */
    fun same(a: Face, b: Face): Boolean {
        if (a.id == b.id) return true
        val bank = bankKey(a.name)
        if (bank.isEmpty() || bank != bankKey(b.name) || a.dueEpochDay != b.dueEpochDay) return false
        val da = digits(a.last4) ?: digitsIn(a.name)
        val db = digits(b.last4) ?: digitsIn(b.name)
        return when {
            da != null && db != null -> da.takeLast(3) == db.takeLast(3) && (da.length < 4 || db.length < 4 || da == db)
            else -> a.amountPaise != null && a.amountPaise == b.amountPaise
        }
    }

    /** Card digits written in a bill's name, such as "card bill ••4242". */
    private fun digitsIn(name: String): String? = Regex("(\\d{3,4})\\s*$").find(name.trim())?.groupValues?.get(1)

    /** Groups [bills] into copies of one bill each, keeping the given order of first appearance. */
    fun group(bills: List<Face>): List<List<Face>> {
        val groups = ArrayList<MutableList<Face>>()
        for (b in bills) {
            val g = groups.firstOrNull { list -> list.any { same(it, b) } }
            if (g != null) g += b else groups += mutableListOf(b)
        }
        return groups
    }
}
