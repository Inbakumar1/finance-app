package com.inbakumar.finance.core.datasafety

import kotlin.test.Test
import kotlin.test.assertEquals

class CsvTest {
    @Test fun quotesOnlyWhenNeeded() {
        assertEquals("Swiggy,\"Dinner, with \"\"Ravi\"\"\",735.00,", Csv.line(listOf("Swiggy", "Dinner, with \"Ravi\"", "735.00", null)))
    }

    @Test fun formulasStayText() {
        assertEquals("'=HYPERLINK(1)", Csv.field("=HYPERLINK(1)"))
        assertEquals("-250.00", Csv.field("-250.00"))
    }

    @Test fun tabAndCarriageReturnFormulasStayText() {
        // Outside audit X4: OWASP lists a leading tab and carriage return too.
        assertEquals("'\t=1+2", Csv.field("\t=1+2"))
        assertEquals("\"'\r=1+2\"", Csv.field("\r=1+2"))
        // Second audit Y14: a leading line feed too.
        assertEquals("\"'\n=1+2\"", Csv.field("\n=1+2"))
        assertEquals("'@SUM(A1)", Csv.field("@SUM(A1)"))
        assertEquals("'+91 98", Csv.field("+91 98"))
        assertEquals("0", Csv.field("0"))
        assertEquals("Café ₹", Csv.field("Café ₹"))
    }

    @Test fun writesHeaderAndRows() {
        val sb = StringBuilder()
        Csv.write(listOf("Date", "Amount"), sequenceOf(listOf("2026-12-19", "735.00")), sb)
        assertEquals("\uFEFFDate,Amount\r\n2026-12-19,735.00\r\n", sb.toString())
    }
}
