package com.inbakumar.finance.app.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.inbakumar.finance.core.insights.MonthTotal
import com.inbakumar.finance.core.insights.PeriodSummary
import com.inbakumar.finance.core.model.Money
import com.inbakumar.finance.core.report.MonthReport
import java.io.OutputStream
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The PDF report (#93): a few A4 pages a person could hand to a family member or an adviser.
 * Cover with the four periods, twelve months as bars, where the money went, what changed this
 * month. Drawn on the phone with Android's own PdfDocument; it never holds card or account
 * numbers, only totals, categories and shop names.
 */
object PdfReport {
    data class Data(
        val made: LocalDate,
        val summaries: List<PeriodSummary.Summary>,
        val months: List<MonthTotal>,
        val month: MonthReport?,
    )

    private const val W = 595
    private const val H = 842
    private const val M = 48f

    private val teal = Color.rgb(14, 107, 107)
    private val clay = Color.rgb(181, 69, 46)
    private val gold = Color.rgb(156, 107, 46)
    private val ink = Color.rgb(28, 28, 30)
    private val grey = Color.rgb(110, 110, 115)
    private val line = Color.rgb(230, 224, 212)

    private fun paint(size: Float, color: Int = ink, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun rupees(paise: Long) = Money.format(Money.roundToRupee(paise)).removeSuffix(".00")

    /** Writes the report to [out]; returns the number of pages. */
    fun write(out: OutputStream, data: Data): Int {
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f
        lateinit var c: Canvas

        fun finish() { page?.let { doc.finishPage(it) } }
        fun newPage() {
            finish()
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            c = page!!.canvas
            y = M
            c.drawText("Aagaaru report · ${data.made.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))}", M, H - 24f, paint(9f, grey))
            c.drawText("Page $pageNo", W - M - 40f, H - 24f, paint(9f, grey))
        }
        fun room(need: Float) { if (y + need > H - 60f) newPage() }
        fun text(s: String, p: Paint, gap: Float = 6f) {
            wrap(s, p, W - 2 * M).forEach { l -> room(p.textSize + gap); y += p.textSize; c.drawText(l, M, y, p); y += gap }
        }
        fun heading(s: String) {
            room(48f); y += 14f
            text(s, paint(16f, teal, bold = true), 8f)
            c.drawLine(M, y, W - M, y, paint(1f, line).apply { strokeWidth = 1f }); y += 10f
        }

        newPage()
        // Cover
        y += 30f
        text("Aagaaru", paint(30f, teal, bold = true), 6f)
        text("Money report", paint(20f, ink), 10f)
        text("Made on this phone from your own entries. No card or account numbers are included.", paint(10f, grey), 18f)

        heading("At a glance")
        data.summaries.forEach { s ->
            room(70f)
            text("${s.kind.label} · ${s.title}", paint(12f, ink, bold = true), 4f)
            val change = s.changePercent?.let { ch -> " · " + (if (ch > 0) "$ch% more" else if (ch < 0) "${-ch}% less" else "same") + " than ${s.compareLabel}" } ?: ""
            text("Spent ${rupees(s.spendPaise)} in ${s.count} spends$change", paint(10f), 3f)
            text("Money in ${rupees(s.moneyInPaise)} · left over ${rupees(s.netPaise)}", paint(10f, grey), 4f)
            splitBar(c, y, s.regularPaise, s.exceptionalPaise, s.unclassifiedPaise); y += 18f
        }
        room(20f)
        legend(c, y); y += 18f

        // Twelve months
        if (data.months.any { it.totalPaise > 0 }) {
            heading("Twelve months of spending")
            room(200f)
            monthBars(c, y, data.months); y += 190f
        }

        // Where the money went, per period
        data.summaries.firstOrNull { it.kind == PeriodSummary.Kind.THIS_MONTH }?.let { s ->
            if (s.top.isNotEmpty()) {
                heading("Where the money went: ${s.title}")
                val max = s.top.maxOf { it.paise }.coerceAtLeast(1)
                s.top.forEach { sh ->
                    room(24f)
                    c.drawText(sh.name, M, y + 12f, paint(10f))
                    c.drawText("${rupees(sh.paise)} · ${sh.percent}%", W - M - 110f, y + 12f, paint(10f, grey))
                    val barW = (W - 2 * M - 260f) * sh.paise / max
                    c.drawRoundRect(RectF(M + 140f, y + 3f, M + 140f + barW, y + 13f), 4f, 4f, paint(1f, teal))
                    y += 22f
                }
            }
        }

        // What happened this month
        data.month?.let { r ->
            heading("What changed this month")
            if (r.overruns.isEmpty() && r.rises.isEmpty() && r.oneOffs.isEmpty()) {
                text("Nothing stood out. Spending was close to usual.", paint(10f))
            }
            r.overruns.forEach { o -> text("Over budget: ${o.category}, ${rupees(o.overByPaise)} over a ${rupees(o.budgetPaise)} budget.", paint(10f, clay)) }
            r.rises.forEach { ch -> text("Up: ${ch.category}, ${rupees(ch.spentPaise)} against a usual ${rupees(ch.typicalPaise)}.", paint(10f)) }
            r.savings.forEach { ch -> text("Down: ${ch.category}, ${rupees(ch.spentPaise)} against a usual ${rupees(ch.typicalPaise)}.", paint(10f, teal)) }
            r.oneOffs.forEach { o -> text("One-off: ${o.merchant} (${o.category}), ${rupees(o.amountPaise)}.", paint(10f, grey)) }
        }

        // Written reading of each period
        heading("In words")
        data.summaries.forEach { s ->
            text("${s.kind.label} (${s.title})", paint(11f, ink, bold = true), 4f)
            s.lines.forEach { l -> text("•  $l", paint(10f), 4f) }
            y += 6f
        }

        finish()
        doc.writeTo(out)
        doc.close()
        return pageNo
    }

    private fun splitBar(c: Canvas, top: Float, regular: Long, exceptional: Long, review: Long) {
        val total = (regular + exceptional + review).coerceAtLeast(1)
        val width = W - 2 * M
        var x = M
        c.drawRoundRect(RectF(M, top, M + width, top + 10f), 5f, 5f, paint(1f, line))
        listOf(regular to teal, exceptional to clay, review to grey).forEach { (v, col) ->
            val w = width * v / total
            if (w > 0f) c.drawRect(RectF(x, top, x + w, top + 10f), paint(1f, col))
            x += w
        }
    }

    private fun legend(c: Canvas, top: Float) {
        var x = M
        listOf("Regular" to teal, "Exceptional" to clay, "Review" to grey).forEach { (label, col) ->
            c.drawRect(RectF(x, top, x + 10f, top + 10f), paint(1f, col))
            c.drawText(label, x + 14f, top + 9f, paint(9f, grey))
            x += 90f
        }
    }

    private fun monthBars(c: Canvas, top: Float, months: List<MonthTotal>) {
        val chartH = 150f
        val width = W - 2 * M
        val max = months.maxOf { it.totalPaise }.coerceAtLeast(1)
        val avg = months.filter { it.totalPaise > 0 }.map { it.totalPaise }.average().takeIf { !it.isNaN() } ?: 0.0
        val slot = width / months.size
        months.forEachIndexed { i, m ->
            val h = chartH * m.totalPaise / max
            val x = M + i * slot
            c.drawRoundRect(RectF(x + 6f, top + chartH - h, x + slot - 6f, top + chartH), 3f, 3f, paint(1f, if (m.totalPaise > avg * 1.15) clay else teal))
            c.drawText(com.inbakumar.finance.core.period.FinMonth.nameMonth(m.month, com.inbakumar.finance.app.data.Period.startDay).month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), x + 6f, top + chartH + 14f, paint(8f, grey))
        }
        val ay = top + chartH - (chartH * avg / max).toFloat()
        c.drawLine(M, ay, M + width, ay, paint(1f, gold).apply { strokeWidth = 1f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(4f, 4f), 0f) })
        c.drawText("Average ${rupees(avg.toLong())}", M, top - 4f, paint(9f, gold))
    }

    /** Splits [s] into lines that fit [width] with [p]. */
    private fun wrap(s: String, p: Paint, width: Float): List<String> {
        val out = mutableListOf<String>()
        var line = StringBuilder()
        s.split(' ').forEach { word ->
            val tryLine = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(tryLine) <= width) line = StringBuilder(tryLine) else {
                if (line.isNotEmpty()) out += line.toString()
                line = StringBuilder(word)
            }
        }
        if (line.isNotEmpty()) out += line.toString()
        return out.ifEmpty { listOf("") }
    }
}
