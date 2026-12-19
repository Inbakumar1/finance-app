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

    @Test fun writesHeaderAndRows() {
        val sb = StringBuilder()
        Csv.write(listOf("Date", "Amount"), sequenceOf(listOf("2026-12-19", "735.00")), sb)
        assertEquals("\uFEFFDate,Amount\r\n2026-12-19,735.00\r\n", sb.toString())
    }
}
