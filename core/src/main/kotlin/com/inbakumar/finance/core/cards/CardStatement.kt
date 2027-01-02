package com.inbakumar.finance.core.cards

import com.inbakumar.finance.core.importer.Found
import com.inbakumar.finance.core.importer.StatementCsv
import java.time.LocalDate
import java.time.Month
import java.time.format.DateTimeFormatter

/**
 * 1.4.0 (C3 to C6): a credit card statement read from the text of its PDF. Each bank lays its
 * statement out its own way, so this reads by pattern, not by position: a line that starts with a
 * date and ends with an amount is a transaction; labelled lines give the statement date, the due
 * date, the dues and the points summary. Lines it can't place are counted, never guessed.
 */
data class CardStatement(
    val last4: String?,
    val statementDate: LocalDate?,
    val dueDate: LocalDate?,
    val totalDuePaise: Long?,
    val minimumDuePaise: Long?,
    val lines: List<Line>,
    val points: Points?,
    val unreadLines: Int,
) {
    enum class Kind { PURCHASE, PAYMENT, REFUND, CASHBACK, ANNUAL_FEE, JOINING_FEE, GST, INTEREST, LATE_FEE, FOREX, EMI, CASH_FEE, FUEL_SURCHARGE, OTHER_FEE }

    data class Line(val date: LocalDate, val text: String, val amountPaise: Long, val credit: Boolean, val kind: Kind) {
        val isCharge: Boolean get() = kind in CHARGES
    }

    /** The points summary, when the statement shows one; any part may be missing. */
    data class Points(val opening: Long?, val earned: Long?, val redeemed: Long?, val closing: Long?, val expiring: Long?, val expiringOn: LocalDate?)

    val purchases: List<Line> get() = lines.filter { it.kind == Kind.PURCHASE }
    val charges: List<Line> get() = lines.filter { it.isCharge && !it.credit }
    val payments: List<Line> get() = lines.filter { it.kind == Kind.PAYMENT }

    /** Purchases and refunds as payments to run through the import's repeat check. */
    fun found(): List<Found> = lines.filter { it.kind == Kind.PURCHASE || it.kind == Kind.REFUND }.mapIndexed { i, l ->
        Found(
            date = l.date, time = null, amountPaise = l.amountPaise, moneyIn = l.credit,
            name = l.text.take(60), ref = null, last4 = last4, card = true, line = i + 1,
        )
    }

    companion object {
        val CHARGES = setOf(Kind.ANNUAL_FEE, Kind.JOINING_FEE, Kind.GST, Kind.INTEREST, Kind.LATE_FEE, Kind.FOREX, Kind.EMI, Kind.CASH_FEE, Kind.FUEL_SURCHARGE, Kind.OTHER_FEE)
    }
}

object CardStatementReader {
    private const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"
    private val numericDate = Regex("""^(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{2,4})""")
    private val wordDate = Regex("""^(\d{1,2})[\s\-]?($MONTHS)[a-z]*[\s\-,]*(\d{2,4})""", RegexOption.IGNORE_CASE)
    private val anyDate = Regex("""(\d{1,2}[/\-.]\d{1,2}[/\-.]\d{2,4}|\d{1,2}[\s\-]?(?:$MONTHS)[a-z]*[\s\-,]*\d{2,4})""", RegexOption.IGNORE_CASE)
    private val amountEnd = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})*(?:\.\d{1,2})?|\d+(?:\.\d{1,2})?)\s*(cr|dr|c|d|\+|-)?\s*$""", RegexOption.IGNORE_CASE)
    private val amountAny = Regex("""(?:₹|rs\.?|inr)?\s*(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+\.\d{2}|\d+)""", RegexOption.IGNORE_CASE)
    private val cardNo = Regex("""(?:[x*\d]{4}[\s\-]?){3}(\d{4})""", RegexOption.IGNORE_CASE)
    private val timePart = Regex("""^\s*\d{1,2}:\d{2}(:\d{2})?(\s*[ap]m)?""", RegexOption.IGNORE_CASE)

    /** [lines] in reading order, top to bottom, left to right. */
    fun read(lines: List<String>): CardStatement {
        val clean = lines.map { it.replace('\u00a0', ' ').replace(Regex("""\s+"""), " ").trim() }.filter { it.isNotEmpty() }
        val all = clean.joinToString("\n")
        val last4 = clean.firstNotNullOfOrNull { l -> if (Regex("card", RegexOption.IGNORE_CASE).containsMatchIn(l) || cardNo.containsMatchIn(l)) cardNo.find(l)?.groupValues?.get(1) else null }
        val statementDate = labelDate(clean, listOf("statement date", "statement generation date", "bill date", "statement period"))
        val dueDate = labelDate(clean, listOf("payment due date", "due date", "pay by"))
        val totalDue = labelAmount(clean, listOf("total amount due", "total dues", "total due", "amount due", "total outstanding"))
        val minDue = labelAmount(clean, listOf("minimum amount due", "minimum due", "min. amount due", "min amount due"))
        val out = ArrayList<CardStatement.Line>()
        var unread = 0
        for (l in clean) {
            val date = startDate(l) ?: continue
            var rest = l.substring(date.second).trim()
            timePart.find(rest)?.let { rest = rest.substring(it.range.last + 1).trim() }
            val m = amountEnd.find(rest)
            if (m == null || m.range.first == 0) { unread++; continue }
            val text = rest.substring(0, m.range.first).trim().trimEnd('₹').trim()
            if (text.isBlank() || text.length < 2) { unread++; continue }
            if (isSummaryLabel(text)) continue
            val paise = StatementCsv.paise(m.groupValues[1])
            if (paise == null) { unread++; continue }
            if (paise <= 0) continue
            val mark = m.groupValues[2].lowercase()
            val credit = mark == "cr" || mark == "c" || mark == "+" || creditWords.containsMatchIn(text) && mark != "dr" && mark != "d"
            out += CardStatement.Line(date.first, text.take(80), paise, credit, kindOf(text, credit))
        }
        return CardStatement(last4, statementDate, dueDate, totalDue, minDue, out, points(clean, all), unread)
    }

    private val creditWords = Regex("""\b(payment received|thank you|refund|reversal|cashback|credit adj|credited)\b""", RegexOption.IGNORE_CASE)

    private fun isSummaryLabel(text: String) = Regex("""^(opening balance|closing balance|previous balance|total|statement|payment due|minimum)""", RegexOption.IGNORE_CASE).containsMatchIn(text)

    fun kindOf(text: String, credit: Boolean): CardStatement.Kind {
        val t = text.lowercase()
        fun has(vararg w: String) = w.any { t.contains(it) }
        return when {
            credit && has("payment", "thank you", "neft", "imps", "upi", "autopay", "bbps") && !has("refund", "reversal", "cashback") -> CardStatement.Kind.PAYMENT
            credit && has("cashback", "cash back") -> CardStatement.Kind.CASHBACK
            credit -> CardStatement.Kind.REFUND
            has("igst", "cgst", "sgst", "gst", "service tax") -> CardStatement.Kind.GST
            has("late payment", "late fee", "late charge") -> CardStatement.Kind.LATE_FEE
            has("finance charge", "interest", "retail finance") -> CardStatement.Kind.INTEREST
            has("annual fee", "renewal fee", "membership fee", "annual membership") -> CardStatement.Kind.ANNUAL_FEE
            has("joining fee") -> CardStatement.Kind.JOINING_FEE
            has("markup", "mark up", "cross currency", "forex", "foreign currency transaction fee", "dcc") -> CardStatement.Kind.FOREX
            has("emi", "instalment", "installment", "principal amount", "processing fee for emi") -> CardStatement.Kind.EMI
            has("cash advance", "cash withdrawal fee", "atm fee") -> CardStatement.Kind.CASH_FEE
            has("fuel surcharge") -> CardStatement.Kind.FUEL_SURCHARGE
            has("overlimit", "over limit", "charge slip", "reissue", "rent transaction fee", "wallet load fee", "processing fee", "convenience fee") -> CardStatement.Kind.OTHER_FEE
            else -> CardStatement.Kind.PURCHASE
        }
    }

    /** A date at the very start of a line, and where it ends. */
    internal fun startDate(line: String): Pair<LocalDate, Int>? {
        numericDate.find(line)?.let { m ->
            val d = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt(); var y = m.groupValues[3].toInt()
            if (y < 100) y += 2000
            return runCatching { LocalDate.of(y, mo, d) }.getOrNull()?.let { it to m.range.last + 1 }
        }
        wordDate.find(line)?.let { m ->
            val month = Month.entries.firstOrNull { it.name.lowercase().startsWith(m.groupValues[2].lowercase()) } ?: return null
            var y = m.groupValues[3].toInt(); if (y < 100) y += 2000
            return runCatching { LocalDate.of(y, month, m.groupValues[1].toInt()) }.getOrNull()?.let { it to m.range.last + 1 }
        }
        return null
    }

    internal fun parseDate(text: String): LocalDate? = anyDate.find(text)?.let { startDate(it.value)?.first }

    /** The date on a labelled line, or on the line after it (many layouts put the value below). */
    private fun labelDate(lines: List<String>, labels: List<String>): LocalDate? {
        for ((i, l) in lines.withIndex()) {
            val low = l.lowercase()
            val at = labels.firstNotNullOfOrNull { lb -> low.indexOf(lb).takeIf { it >= 0 }?.let { it + lb.length } } ?: continue
            parseDate(l.substring(at))?.let { return it }
            lines.getOrNull(i + 1)?.let { parseDate(it) }?.let { return it }
        }
        return null
    }

    private fun labelAmount(lines: List<String>, labels: List<String>): Long? {
        for ((i, l) in lines.withIndex()) {
            val low = l.lowercase()
            val lb = labels.firstOrNull { low.contains(it) } ?: continue
            val after = l.substring(low.indexOf(lb) + lb.length)
            val m = amountAny.findAll(after).map { it.groupValues[1] }.firstOrNull { it.contains('.') || it.contains(',') }
                ?: lines.getOrNull(i + 1)?.let { n -> amountAny.findAll(n).map { it.groupValues[1] }.firstOrNull { it.contains('.') || it.contains(',') } }
            m?.let { StatementCsv.paise(it) }?.let { return it }
        }
        return null
    }

    private fun points(lines: List<String>, all: String): CardStatement.Points? {
        if (!Regex("""reward|points|cashback earned|edge miles|neucoins""", RegexOption.IGNORE_CASE).containsMatchIn(all)) return null
        fun near(vararg words: String): Long? {
            for ((i, l) in lines.withIndex()) {
                val low = l.lowercase()
                if (!low.contains("point") && !low.contains("reward") && !low.contains("miles") && !lines.getOrNull(i - 1).orEmpty().lowercase().contains("point")) continue
                val w = words.firstOrNull { low.contains(it) } ?: continue
                val tail = l.substring(low.indexOf(w) + w.length)
                Regex("""(\d[\d,]*)""").find(tail)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull()?.let { return it }
            }
            return null
        }
        val opening = near("opening", "previous balance", "brought forward")
        val earned = near("earned", "accrued", "credited this")
        val redeemed = near("redeemed", "used")
        val closing = near("closing", "available", "balance")
        val expiring = near("expiring", "expire", "lapse")
        val expiringOn = lines.firstOrNull { Regex("expir", RegexOption.IGNORE_CASE).containsMatchIn(it) }?.let { parseDate(it) }
        if (listOf(opening, earned, redeemed, closing, expiring).all { it == null }) return null
        return CardStatement.Points(opening, earned, redeemed, closing, expiring, expiringOn)
    }

    val dayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")
}
