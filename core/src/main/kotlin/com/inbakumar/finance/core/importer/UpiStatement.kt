package com.inbakumar.finance.core.importer

import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 1.3.0 (I1): a UPI app's statement (Excel or CSV rows) to [Found] payments. The header row is found
 * by its column names (date, time, details, reference, type, account, amount), so title rows above it
 * and notes below it are skipped. A file without such a header is not a UPI statement: [Result.layout]
 * is false and the column picker takes over.
 */
object UpiStatement {
    data class Result(val found: List<Found>, val skipped: Int, val layout: Boolean, val header: List<String> = emptyList())

    private data class Columns(
        val date: Int, val time: Int?, val details: Int?, val ref: Int?, val type: Int?, val account: Int?, val amount: Int,
    )

    fun read(rows: List<List<String>>): Result {
        val at = rows.indexOfFirst { columns(it) != null }
        if (at < 0) return Result(emptyList(), 0, layout = false)
        val c = columns(rows[at])!!
        val out = ArrayList<Found>()
        var skipped = 0
        rows.drop(at + 1).forEachIndexed { i, r ->
            fun cell(ix: Int?) = ix?.let { r.getOrNull(it) }?.trim().orEmpty()
            val amountText = cell(c.amount)
            if (r.all { it.isBlank() } || amountText.none(Char::isDigit)) return@forEachIndexed
            val dateText = cell(c.date)
            val date = date(dateText)
            val paise = StatementCsv.paise(amountText)?.let { kotlin.math.abs(it) }
            if (date == null || paise == null || paise == 0L) { skipped++; return@forEachIndexed }
            val details = cell(c.details)
            val type = cell(c.type).lowercase()
            val moneyIn = when {
                type.startsWith("cr") || type == "received" -> true
                type.startsWith("dr") || type.startsWith("deb") || type == "paid" || type == "sent" -> false
                details.lowercase().startsWith("received from") -> true
                StatementCsv.paise(amountText)?.let { it < 0 } == true -> false
                else -> false
            }
            val account = cell(c.account)
            out += Found(
                date = date,
                time = c.time?.let { time(cell(it)) } ?: timeFromSerial(dateText),
                amountPaise = paise,
                moneyIn = moneyIn,
                name = name(details),
                ref = ref(cell(c.ref)),
                last4 = lastDigits(account),
                card = isCard(account),
                line = at + 2 + i,
            )
        }
        return Result(out, skipped, layout = true, header = rows[at])
    }

    private fun columns(row: List<String>): Columns? {
        val h = row.map { it.trim().lowercase() }
        fun find(vararg words: String): Int? = h.indexOfFirst { cell -> words.any { w -> cell == w || cell.startsWith("$w ") || cell.contains(w) } }.takeIf { it >= 0 }
        val date = h.indexOfFirst { it == "date" || it.startsWith("date") || it == "transaction date" || it == "txn date" }.takeIf { it >= 0 } ?: return null
        val amount = find("amount", "amt") ?: return null
        val details = find("transaction details", "details", "description", "narration", "paid to", "name")
        val type = find("type", "dr/cr", "debit/credit")
        val ref = find("utr", "upi ref", "ref no", "reference", "rrn")
        // A UPI statement says who was paid and which way; a plain table of dates and amounts isn't one.
        if (details == null || (type == null && ref == null)) return null
        return Columns(
            date = date,
            time = h.indexOfFirst { it == "time" || it.startsWith("time") }.takeIf { it >= 0 && it != date },
            details = details, ref = ref, type = type,
            account = find("instrument", "paid by", "account", "payment method", "bank"),
            amount = amount,
        )
    }

    private val textDates = listOf(
        "dd MMM, yyyy", "d MMM, yyyy", "MMM dd, yyyy", "MMM d, yyyy", "dd MMM yyyy", "d MMM yyyy",
        "yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "dd-MMM-yyyy", "d/M/yyyy",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    /** An Excel day number ("46024" or "46024.5"), or a written date, with or without a time after it. */
    fun date(text: String): LocalDate? {
        val t = text.trim()
        t.toDoubleOrNull()?.let { n -> return if (n in 20_000.0..80_000.0) LocalDate.of(1899, 12, 30).plusDays(n.toLong()) else null }
        val dayPart = t.substringBefore('T').let { if (Regex("""^\d{4}-\d{2}-\d{2} """).containsMatchIn(it)) it.substringBefore(' ') else it }
        for (f in textDates) runCatching { return LocalDate.parse(dayPart, f) }
        return StatementCsv.date(t)
    }

    private val clock = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?\s*([ap]\.?m\.?)?$""", RegexOption.IGNORE_CASE)

    fun time(text: String): LocalTime? {
        val t = text.trim()
        t.toDoubleOrNull()?.let { f -> if (f in 0.0..0.99999) return fraction(f) }
        val m = clock.find(t) ?: return null
        var hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        val pm = m.groupValues[4].lowercase().startsWith("p")
        val am = m.groupValues[4].lowercase().startsWith("a")
        if (pm && hour < 12) hour += 12
        if (am && hour == 12) hour = 0
        if (hour > 23 || minute > 59) return null
        return LocalTime.of(hour, minute, m.groupValues[3].toIntOrNull()?.coerceIn(0, 59) ?: 0)
    }

    private fun timeFromSerial(dateText: String): LocalTime? =
        dateText.trim().toDoubleOrNull()?.let { it - kotlin.math.floor(it) }?.takeIf { it > 0.0 }?.let(::fraction)

    private fun fraction(f: Double): LocalTime = LocalTime.ofSecondOfDay(Math.round(f * 86_400).coerceIn(0, 86_399))

    private val lead = Regex("""^(paid to|received from|payment to|payment from|sent to|bill paid\s*-?|transfer to|transfer from)\s*""", RegexOption.IGNORE_CASE)

    fun name(details: String): String? = lead.replace(details.trim(), "").trim().take(60).ifBlank { null }

    /** "123456789012", "1.23456789012E11" or "123456789012.0" all give "123456789012". */
    fun ref(text: String): String? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val plain = t.toBigDecimalOrNull()?.let { runCatching { it.setScale(0, java.math.RoundingMode.UNNECESSARY).toPlainString() }.getOrNull() } ?: t
        val clean = plain.filter { it.isLetterOrDigit() }
        return clean.takeIf { it.length in 6..40 && it.any(Char::isDigit) }
    }

    private fun String.toBigDecimalOrNull(): BigDecimal? = runCatching { BigDecimal(this) }.getOrNull()

    /** The digits at the end of "XXXXXX1234" or a masked card number; null when it shows none. */
    fun lastDigits(account: String): String? =
        Regex("""(\d{2,4})\s*$""").find(account.trim())?.groupValues?.get(1)

    private fun isCard(account: String): Boolean =
        account.contains("card", ignoreCase = true) || Regex("""\d{6}[xX*]{4,}\d{2,4}""").containsMatchIn(account)
}
