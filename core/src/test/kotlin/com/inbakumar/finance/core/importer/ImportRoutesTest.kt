package com.inbakumar.finance.core.importer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 1.3.0: statement and screenshot import. Every name, number and amount here is made up. */
class ImportRoutesTest {
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun xlsx(sheet: String, shared: String?): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("xl/workbook.xml")); z.write("<workbook/>".toByteArray()); z.closeEntry()
            shared?.let { z.putNextEntry(ZipEntry("xl/sharedStrings.xml")); z.write(it.toByteArray()); z.closeEntry() }
            z.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml")); z.write(sheet.toByteArray()); z.closeEntry()
        }
        return out.toByteArray()
    }

    @Test fun excelCellsOfEveryKindAreRead() {
        val shared = "<sst><si><t>Date</t></si><si><r><t>Tea </t></r><r><t>&amp; Snacks</t></r></si><si/></sst>"
        val sheet = """<worksheet><sheetData>
            <row r="1"><c r="A1" t="s"><v>0</v></c><c r="C1" t="inlineStr"><is><t>Inline</t></is></c></row>
            <row r="2"><c r="A2" t="s"><v>1</v></c><c r="B2"><v>46023.5</v></c><c r="C2" t="s"><v>2</v></c><c r="D2" t="b"><v>1</v></c></row>
        </sheetData></worksheet>"""
        val rows = Xlsx.rows(xlsx(sheet, shared).inputStream())
        assertEquals(listOf("Date", "", "Inline"), rows[0])
        assertEquals(listOf("Tea & Snacks", "46023.5", "", "TRUE"), rows[1])
        assertEquals(27, Xlsx.columnIndex("AB"))
    }

    @Test fun aFileThatIsNotExcelSaysSo() {
        val zip = ByteArrayOutputStream().also { ZipOutputStream(it).use { z -> z.putNextEntry(ZipEntry("a.txt")); z.closeEntry() } }.toByteArray()
        assertTrue(runCatching { Xlsx.rows(zip.inputStream()) }.exceptionOrNull() is Xlsx.NotExcel)
    }

    private val statement = listOf(
        listOf("Transaction Statement for a sample account"),
        listOf("Duration", "01 Dec, 2026 - 31 Dec, 2026"),
        emptyList(),
        listOf("Date", "Time", "Transaction Details", "Transaction ID", "UPI Ref No", "Type", "Credit/debit instrument", "Amount"),
        listOf("46019", "09:05:10", "Paid to Sample Tea Stall", "T1", "1.00000000001E11", "DEBIT", "Paid by XXXXXX1111", "25.0"),
        listOf("46019", "21:40:00", "Received from A Friend", "T2", "100000000002.0", "CREDIT", "Credited to XXXXXX1111", "500"),
        listOf("46020", "13:00:00", "Paid to Sample Fuel Point", "T3", "100000000003", "DEBIT", "Paid by 123456XXXXXXXX99", "1,234.50"),
        listOf("bad date", "10:00:00", "Paid to Nowhere", "T4", "100000000004", "DEBIT", "Paid by XXXXXX1111", "10"),
        emptyList(),
        listOf("This is a system generated statement."),
    )

    @Test fun aUpiStatementIsReadPastItsTitleAndNotes() {
        val r = UpiStatement.read(statement)
        assertTrue(r.layout)
        assertEquals(3, r.found.size)
        assertEquals(1, r.skipped)
        val tea = r.found[0]
        assertEquals(LocalDate.of(2025, 12, 28), tea.date)
        assertEquals(LocalTime.of(9, 5, 10), tea.time)
        assertEquals(2500L, tea.amountPaise)
        assertEquals("Sample Tea Stall", tea.name)
        assertEquals("100000000001", tea.ref)
        assertEquals("1111", tea.last4)
        assertFalse(tea.moneyIn)
        assertTrue(r.found[1].moneyIn)
        assertEquals("100000000002", r.found[1].ref)
        assertTrue(r.found[2].card)
        assertEquals("99", r.found[2].last4)
        assertEquals(123450L, r.found[2].amountPaise)
    }

    @Test fun aPlainTableIsNotTakenForAUpiStatement() {
        assertFalse(UpiStatement.read(listOf(listOf("Date", "Amount"), listOf("01/12/2026", "10"))).layout)
    }

    @Test fun writtenDatesAndTimesAreRead() {
        assertEquals(LocalDate.of(2026, 12, 3), UpiStatement.date("03 Dec, 2026"))
        assertEquals(LocalDate.of(2026, 12, 3), UpiStatement.date("2026-12-03 00:00:00"))
        assertEquals(LocalTime.of(15, 10), UpiStatement.time("3:10 PM"))
        assertEquals(LocalTime.of(12, 0), UpiStatement.time("0.5"))
    }

    private fun line(text: String, left: Int, top: Int, right: Int = left + 300, h: Int = 40) = ScreenshotText.Line(text, left, top, right, top + h)

    @Test fun aHistoryScreenshotGivesItsPaymentsNotItsMonthTotal() {
        val taken = LocalDateTime.of(2030, 3, 15, 9, 0)
        val lines = listOf(
            line("MAR 2030", 60, 600), line("₹999", 700, 600, 800),
            line("Paid to", 200, 720), line("ALPHA KIOSK", 200, 770), line("₹45", 760, 770, 840), line("2 hours ago", 200, 840), line("Debited from", 600, 840),
            line("Paid to", 200, 1000), line("BETA FOODS MARKETING ...", 200, 1050), line("₹78", 740, 1050, 840), line("1 day ago", 200, 1120),
        )
        val f = ScreenshotText.read(lines, 900, taken)
        assertEquals(2, f.size)
        assertEquals("ALPHA KIOSK", f[0].name)
        assertEquals(4500L, f[0].amountPaise)
        assertEquals(LocalDate.of(2030, 3, 15), f[0].date)
        assertTrue(f[0].timeGuessed)
        assertEquals("BETA FOODS MARKETING", f[1].name)
        assertEquals(LocalDate.of(2030, 3, 14), f[1].date)
        assertNull(f[1].time)
    }

    @Test fun aScreenshotWithDayAndTimeUsesTheMonthHeaderForTheYear() {
        val taken = LocalDateTime.of(2030, 4, 2, 8, 0)
        val lines = listOf(
            line("Total Spent", 450, 580), line("MARCH 2030", 20, 600), line("₹9,999.99", 430, 620, 580),
            line("GAMMA CHEMIST", 100, 700), line("₹321", 500, 700, 580), line("14 Mar, 3:10 PM", 100, 740), line("Paid from", 450, 740),
            line("Delta Fuel Station Two", 100, 820), line("Far Side", 100, 860), line("₹1,234.50", 450, 850, 580), line("9 Mar, 8:05 AM", 100, 900),
        )
        val f = ScreenshotText.read(lines, 588, taken)
        assertEquals(2, f.size)
        assertEquals(LocalDate.of(2030, 3, 14), f[0].date)
        assertEquals(LocalTime.of(15, 10), f[0].time)
        assertTrue(f[0].exact)
        assertEquals("Delta Fuel Station Two Far Side", f[1].name)
        assertEquals(123450L, f[1].amountPaise)
    }

    @Test fun aRupeeSignTheTextReaderMisreadsStillGivesTheAmount() {
        assertEquals(4500L to false, ScreenshotText.amountOf("F45"))
        assertEquals(123450L to false, ScreenshotText.amountOf("Z1,234.50"))
        assertEquals(4500L to false, ScreenshotText.amountOf("₹ 45"))
        assertEquals(32100L to true, ScreenshotText.amountOf("2321"))
        assertEquals(99900L to true, ScreenshotText.amountOf("999"))
        assertEquals(1234500L to true, ScreenshotText.amountOf("12,345"))
        assertNull(ScreenshotText.amountOf("Paid from"))
        assertNull(ScreenshotText.amountOf("3:10"))
    }

    @Test fun aScreenshotWithSpacedHeaderAndNoReadableSignIsStillRead() {
        val taken = LocalDateTime.of(2030, 4, 2, 8, 0)
        val lines = listOf(
            line("Total Spent", 450, 580), line("M A R C H  2 0 3 0", 20, 600), line("F9,999.99", 430, 620, 580),
            line("GAMMA CHEMIST", 100, 700), line("*321", 500, 700, 580), line("14 Mar, 3:10 PM UPI", 100, 740), line("Paid from", 450, 740),
            line("Delta Fuel Station", 100, 820), line("2999", 470, 820, 580), line("9 Mar, 8:05 AM", 100, 860),
        )
        val f = ScreenshotText.read(lines, 588, taken)
        assertEquals(2, f.size)
        assertEquals(32100L, f[0].amountPaise)
        assertEquals(LocalDate.of(2030, 3, 14), f[0].date)
        assertTrue(!f[0].amountDoubt)
        assertEquals(99900L, f[1].amountPaise)
        assertTrue(f[1].amountDoubt)
        val seen = ScreenshotText.seen(lines, 588)
        assertEquals(3, seen.amounts)
        assertEquals(2, seen.dates)
    }

    private fun at(d: LocalDate, h: Int, m: Int) = d.atTime(h, m).atZone(zone).toInstant().toEpochMilli()
    private val day = LocalDate.of(2030, 3, 14)

    @Test fun repeatsAreSortedIntoSureMaybeAndNew() {
        val saved = listOf(
            ImportMatch.Saved(1, at(day, 9, 6), 2500, false, "100000000001", "1111", "SAMPLE TEA"),
            ImportMatch.Saved(2, at(day, 13, 3), 50000, false, null, null, "Other Shop"),
            ImportMatch.Saved(3, at(day, 18, 0), 30000, false, null, null, "Email Shop"),
            ImportMatch.Saved(4, at(day, 20, 0), 7000, false, "999999999999", null, "Cafe"),
        )
        val found = listOf(
            Found(day, LocalTime.of(9, 5), 2500, false, "Sample Tea Stall", "100000000001", "1111"),
            Found(day, LocalTime.of(9, 7), 2500, false, "Sample Tea Stall", "100000000009", "1111"),
            Found(day, LocalTime.of(13, 0), 50000, false, "Sample Fuel", null, null),
            Found(day, null, 30000, false, "Email Shop Ltd", null, null),
            Found(day, LocalTime.of(20, 1), 7000, false, "Cafe", "111111111111", null),
        )
        val r = ImportMatch.sort(found, saved, zone).map { it.verdict }
        assertEquals(
            listOf(ImportMatch.Verdict.SURE, ImportMatch.Verdict.NEW, ImportMatch.Verdict.MAYBE, ImportMatch.Verdict.SURE, ImportMatch.Verdict.NEW),
            r,
        )
    }

    @Test fun shopNamesMatchOnARealWord() {
        assertTrue(ImportMatch.namesMatch("SAMPLE SNACKS MARKETING ...", "Sample Snacks Pvt Ltd"))
        assertFalse(ImportMatch.namesMatch("Sample Marketing", "Other Marketing"))
        assertEquals("123456789012", ImportMatch.refKey("UPI/9123456789012"))
    }
}
