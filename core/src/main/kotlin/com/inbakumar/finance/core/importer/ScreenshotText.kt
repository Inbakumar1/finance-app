package com.inbakumar.finance.core.importer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Month

/**
 * 1.3.0 (I3): payments read from the text of a payment app's history screenshot. The phone's text
 * reader gives each line with its box; a payment is an amount on the right ("₹120") with a name on its
 * left and a date below the name ("1 day ago", "14 Mar, 3:10 PM" or "14 Mar 2030"). Month totals
 * ("MAR 2030 ₹999", "Total Spent") have no date under them and are left out.
 */
object ScreenshotText {
    /** One line of text and where it sits on the picture, in pixels. */
    data class Line(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val height: Int get() = (bottom - top).coerceAtLeast(1)
        val middle: Int get() = (top + bottom) / 2
    }

    /**
     * 1.3.1 (I7): the phone's text reader knows Latin letters, not the rupee sign, so "₹590" can come
     * back as "F590", "Z590", "*590", "2590" or "590". Group 2 is the sign as read (any one character
     * that is not a digit), group 3 the figure.
     */
    private val amountRe = Regex("""^([+-])?\s*(₹|rs\.?|inr|[^\d\s+.,-])?\s*(\d[\d,]*(?:\.\d{1,2})?)$""", RegexOption.IGNORE_CASE)
    private val groupedRe = Regex("""^(\d{1,3}|\d{1,2}(,\d{2})*,\d{3}|\d{1,3}(,\d{3})+)(\.\d{1,2})?$""")

    /** The amount in paise, and true when no sign was read so the figure may be off. */
    internal fun amountOf(text: String): Pair<Long, Boolean>? {
        val m = amountRe.matchEntire(text.trim()) ?: return null
        val figure = m.groupValues[3]
        if (m.groupValues[2].isNotEmpty()) return StatementCsv.paise(figure)?.let { it to false }
        // No sign read. Payment apps write commas from 1,000 up, so "2590" with no comma is most
        // likely "₹590" with the sign read as a 2.
        val rest = figure.drop(1)
        val read = if (figure.startsWith("2") && !groupedRe.matches(figure) && groupedRe.matches(rest)) rest else figure
        return StatementCsv.paise(read)?.let { it to true }
    }

    private fun isAmount(text: String) = amountOf(text) != null

    /** 1.3.1 (I7): what the phone saw, for the message when no payment is found. */
    data class Seen(val lines: Int, val amounts: Int, val dates: Int)

    fun seen(lines: List<Line>, width: Int): Seen {
        val t = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        return Seen(t.size, t.count { it.left > width * 0.5 && isAmount(it.text) }, t.count { isDate(it.text) })
    }
    private val labelRe = Regex("""^(paid to|received from|paid from|debited from|credited to|sent to|paid by|refund from)\b.*""", RegexOption.IGNORE_CASE)
    private val moneyInRe = Regex("""^(received from|credited to|refund from)\b""", RegexOption.IGNORE_CASE)
    private val headerRe = Regex("""^(jan(uary)?|feb(ruary)?|mar(ch)?|apr(il)?|may|june?|july?|aug(ust)?|sep(tember)?|oct(ober)?|nov(ember)?|dec(ember)?)\s+(\d{4})$""", RegexOption.IGNORE_CASE)
    private val totalRe = Regex("""total\s+(spent|received)""", RegexOption.IGNORE_CASE)
    private val relativeRe = Regex("""^(\d+|a|an)\s+(min(ute)?|hour|hr|day|week)s?\s+ago$""", RegexOption.IGNORE_CASE)
    private val absoluteRe = Regex(
        """^(\d{1,2})\s+(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*,?(?:\s+(\d{4}))?(?:,?\s+(\d{1,2}):(\d{2})\s*([ap]m)?)?""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [width] is the picture's width; [takenAt] is when the screenshot was taken, for "1 day ago" and
     * for the year when the screen shows none.
     */
    fun read(lines: List<Line>, width: Int, takenAt: LocalDateTime): List<Found> {
        val sorted = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }.sortedBy { it.top }
        val amounts = sorted.filter { it.left > width * 0.5 && isAmount(it.text) }
        val out = ArrayList<Found>()
        var headerYear: Int? = null
        var lastBottom = 0
        amounts.forEachIndexed { i, a ->
            val nextTop = amounts.getOrNull(i + 1)?.top ?: Int.MAX_VALUE
            // A month header above this row gives the year.
            sorted.filter { it.bottom <= a.top + a.height && it.top >= lastBottom - a.height }
                .mapNotNull { yearOfHeader(it.text) }
                .lastOrNull()?.let { headerYear = it }
            val left = sorted.filter { it.right <= a.left && it.left < width * 0.6 && it.top >= a.top - 3 * a.height && it.top < nextTop && it.top >= lastBottom - a.height / 2 }
            val dateLine = left.firstOrNull { it.top >= a.top - a.height / 2 && isDate(it.text) }
            val sameRowLabel = left.any { (yearOfHeader(it.text) != null || headerRe.containsMatchIn(it.text) || totalRe.containsMatchIn(it.text)) && kotlin.math.abs(it.middle - a.middle) < 3 * a.height }
            if (dateLine == null || sameRowLabel) { lastBottom = a.bottom; return@forEachIndexed }
            val nameLines = left.filter { it.bottom <= dateLine.top + it.height / 2 && !isDate(it.text) && !labelRe.matches(it.text) && !headerRe.containsMatchIn(it.text) }
            val labels = left.filter { labelRe.matches(it.text) } + sorted.filter { it.left > width * 0.5 && labelRe.matches(it.text) && it.top in a.top..(dateLine.bottom + a.height) }
            val m = amountRe.matchEntire(a.text)!!
            val (paise, doubt) = amountOf(a.text) ?: return@forEachIndexed
            val (date, time, guessed) = resolve(dateLine.text, takenAt, headerYear) ?: run { lastBottom = a.bottom; return@forEachIndexed }
            out += Found(
                date = date, time = time, amountPaise = paise,
                moneyIn = m.groupValues[1] == "+" || labels.any { moneyInRe.containsMatchIn(it.text) },
                name = nameLines.joinToString(" ") { it.text }.replace(Regex("""\s*(\.\.\.|…)$"""), "").trim().take(60).ifBlank { null },
                ref = null, last4 = null, line = out.size + 1, timeGuessed = guessed, amountDoubt = doubt,
            )
            lastBottom = dateLine.bottom
        }
        return out
    }

    /** The year of a month header, also when its letters are spaced out ("D E C E M B E R  2 0 3 0"). */
    private fun yearOfHeader(text: String): Int? {
        val squeezed = text.replace(Regex("""\s+"""), "")
        val m = Regex("""^([a-z]+?)(\d{4})$""", RegexOption.IGNORE_CASE).matchEntire(squeezed) ?: return null
        return if (headerRe.matches(m.groupValues[1] + " " + m.groupValues[2])) m.groupValues[2].toInt() else null
    }

    private fun isDate(text: String): Boolean {
        val t = text.trim().lowercase()
        return relativeRe.matches(t) || t == "just now" || t == "yesterday" || t == "today" || absoluteRe.containsMatchIn(t) && t.first().isDigit()
    }

    /** The day and, when shown, the time; the third value is true when the time is only near ("2 hours ago"). */
    internal fun resolve(text: String, takenAt: LocalDateTime, headerYear: Int?): Triple<LocalDate, LocalTime?, Boolean>? {
        val t = text.trim().lowercase()
        when (t) {
            "just now" -> return Triple(takenAt.toLocalDate(), takenAt.toLocalTime().withSecond(0).withNano(0), true)
            "today" -> return Triple(takenAt.toLocalDate(), null, false)
            "yesterday" -> return Triple(takenAt.toLocalDate().minusDays(1), null, false)
        }
        relativeRe.matchEntire(t)?.let { m ->
            val n = m.groupValues[1].toIntOrNull() ?: 1
            return when (m.groupValues[2].take(1)) {
                "m" -> takenAt.minusMinutes(n.toLong()).let { Triple(it.toLocalDate(), it.toLocalTime().withSecond(0).withNano(0), true) }
                "h" -> takenAt.minusHours(n.toLong()).let { Triple(it.toLocalDate(), it.toLocalTime().withSecond(0).withNano(0), true) }
                "d" -> Triple(takenAt.toLocalDate().minusDays(n.toLong()), null, false)
                else -> Triple(takenAt.toLocalDate().minusWeeks(n.toLong()), null, false)
            }
        }
        val m = absoluteRe.find(t) ?: return null
        val day = m.groupValues[1].toInt()
        val month = Month.entries.firstOrNull { it.name.lowercase().startsWith(m.groupValues[2]) } ?: return null
        var year = m.groupValues[3].toIntOrNull() ?: headerYear ?: takenAt.year
        val date0 = runCatching { LocalDate.of(year, month, day) }.getOrNull() ?: return null
        val date = if (m.groupValues[3].isEmpty() && headerYear == null && date0.isAfter(takenAt.toLocalDate())) { year -= 1; date0.minusYears(1) } else date0
        val time = m.groupValues[4].toIntOrNull()?.let { h0 ->
            val min = m.groupValues[5].toIntOrNull() ?: 0
            val ap = m.groupValues[6]
            val h = when { ap == "pm" && h0 < 12 -> h0 + 12; ap == "am" && h0 == 12 -> 0; else -> h0 }
            runCatching { LocalTime.of(h, min) }.getOrNull()
        }
        return Triple(date, time, false)
    }
}
