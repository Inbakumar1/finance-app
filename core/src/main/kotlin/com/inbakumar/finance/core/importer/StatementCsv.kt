package com.inbakumar.finance.core.importer

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * CSV import with column mapping (A16, #47): any bank or app export with a date, an amount and a
 * description. Aagaaru guesses which column is which; the user checks the guess before importing.
 */
object StatementCsv {
    /** Which column holds what (indexes into the header). Either [amount] or [debit]/[credit]. */
    data class Mapping(
        val date: Int,
        val description: Int?,
        val amount: Int? = null,
        val debit: Int? = null,
        val credit: Int? = null,
        /** For a single amount column: true when spends are written as negative numbers. */
        val spendsNegative: Boolean = false,
    ) {
        val usable: Boolean get() = date >= 0 && (amount != null || debit != null || credit != null)
    }

    data class Row(val date: LocalDate, val amountPaise: Long, val moneyIn: Boolean, val description: String)

    data class Table(val header: List<String>, val rows: List<List<String>>, val delimiter: Char)

    /** Reads the file: finds the delimiter and the header row (the first row with a date-like column name). */
    fun table(text: String, maxRows: Int = 50_000): Table {
        val sample = text.lineSequence().take(20).joinToString("\n")
        val delimiter = listOf(',', ';', '\t', '|').maxBy { d -> sample.count { it == d } }
        val all = SemicolonCsvReader(text.reader(), delimiter).asSequence().take(maxRows + 30).toList()
        val headerAt = all.indexOfFirst { row -> row.any { cell -> dateWords.any { it in cell.lowercase() } } }.coerceAtLeast(0)
        val header = all.getOrNull(headerAt).orEmpty().map { it.trim() }
        val rows = all.drop(headerAt + 1).filter { r -> r.any { it.isNotBlank() } }.take(maxRows)
        return Table(header, rows, delimiter)
    }

    private val dateWords = listOf("date", "txn date", "transaction date", "value dt")

    fun guess(header: List<String>): Mapping {
        val h = header.map { it.lowercase() }
        fun find(vararg words: String): Int? = h.indexOfFirst { c -> words.any { it in c } }.takeIf { it >= 0 }
        val date = find("txn date", "transaction date", "date") ?: 0
        val debit = find("debit", "withdrawal", "dr amount", "paid out")
        val credit = find("credit", "deposit", "cr amount", "paid in")
        val amount = if (debit == null && credit == null) find("amount", "amt", "value") else null
        val description = find("narration", "description", "particulars", "details", "remarks", "merchant", "payee")
        return Mapping(date, description, amount, debit, credit, spendsNegative = amount != null)
    }

    private val formats = listOf(
        "dd/MM/yyyy", "dd/MM/yy", "dd-MM-yyyy", "dd-MM-yy", "yyyy-MM-dd", "dd MMM yyyy", "dd-MMM-yyyy", "dd-MMM-yy",
        "d/M/yyyy", "d MMM yyyy", "MM/dd/yyyy",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun date(text: String): LocalDate? {
        val full = text.trim()
        // "12/03/2026 14:05" or "2026-03-12T14:05": the date part alone.
        val head = full.substringBefore('T').substringBefore(' ').takeIf { it.length >= 6 }
        for (candidate in listOfNotNull(full, head)) {
            formats.forEach { f -> runCatching { return LocalDate.parse(candidate, f) } }
        }
        return null
    }

    fun paise(text: String): Long? {
        val t = text.replace(Regex("""[₹,\s]|rs\.?|inr""", RegexOption.IGNORE_CASE), "")
        if (t.isEmpty()) return null
        val negative = t.startsWith("-") || (t.startsWith("(") && t.endsWith(")")) || t.endsWith("Dr", true)
        val number = t.trim('(', ')', '-', '+').removeSuffix("Dr").removeSuffix("Cr").removeSuffix("dr").removeSuffix("cr")
        // Second audit Y7: the same exact parser as bank SMS; a value out of range skips the row.
        val p = com.inbakumar.finance.core.model.Money.exactPaise(number) ?: return null
        return if (negative) -p else p
    }

    /** The rows as money in or out; rows without a date or an amount are skipped and counted. */
    fun read(table: Table, m: Mapping): Pair<List<Row>, Int> {
        var skipped = 0
        val out = table.rows.mapNotNull { r ->
            val d = r.getOrNull(m.date)?.let(::date)
            val desc = m.description?.let { r.getOrNull(it) }?.trim().orEmpty().take(80)
            val (paise, moneyIn) = when {
                m.amount != null -> {
                    val v = r.getOrNull(m.amount)?.let(::paise)
                    if (v == null) null else if (m.spendsNegative) (kotlin.math.abs(v) to (v > 0)) else (kotlin.math.abs(v) to (v < 0))
                }
                else -> {
                    val dr = m.debit?.let { r.getOrNull(it) }?.let(::paise)?.let { kotlin.math.abs(it) } ?: 0
                    val cr = m.credit?.let { r.getOrNull(it) }?.let(::paise)?.let { kotlin.math.abs(it) } ?: 0
                    when {
                        dr > 0 -> dr to false
                        cr > 0 -> cr to true
                        else -> null
                    }
                }
            } ?: (null to false)
            if (d == null || paise == null || paise == 0L) { skipped++; null } else Row(d, paise, moneyIn, desc)
        }
        return out to skipped
    }
}
