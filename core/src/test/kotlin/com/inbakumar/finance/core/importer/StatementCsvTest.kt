package com.inbakumar.finance.core.importer

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class StatementCsvTest {
    // Synthetic statements only.
    private val debitCredit = """
        Statement of account
        Account,XXXX0000
        Date,Narration,Ref No,Withdrawal Amt,Deposit Amt,Closing Balance
        01/12/26,UPI-SHOP ONE,000111,250.00,,10000.00
        02/12/26,SALARY DEC,000112,,"50,000.00",60000.00
        03/12/26,Opening note,,,,
    """.trimIndent()

    private val signed = """
        Transaction Date;Description;Amount
        2026-12-05;Cafe;-120.50
        2026-12-06;Refund shop;300
    """.trimIndent()

    @Test
    fun debitAndCreditColumns() {
        val t = StatementCsv.table(debitCredit)
        assertEquals("Narration", t.header[1])
        val m = StatementCsv.guess(t.header)
        assertEquals(3, m.debit); assertEquals(4, m.credit); assertEquals(1, m.description)
        val (rows, skipped) = StatementCsv.read(t, m)
        assertEquals(2, rows.size); assertEquals(1, skipped)
        assertEquals(StatementCsv.Row(LocalDate.of(2026, 12, 1), 25_000, false, "UPI-SHOP ONE"), rows[0])
        assertEquals(5_000_000L, rows[1].amountPaise); assertTrue(rows[1].moneyIn)
    }

    @Test
    fun signedAmountWithSemicolons() {
        val t = StatementCsv.table(signed)
        assertEquals(';', t.delimiter)
        val m = StatementCsv.guess(t.header)
        assertEquals(2, m.amount)
        val (rows, _) = StatementCsv.read(t, m)
        assertEquals(12_050L, rows[0].amountPaise); assertEquals(false, rows[0].moneyIn)
        assertEquals(true, rows[1].moneyIn)
    }

    @Test
    fun datesAndAmounts() {
        assertEquals(LocalDate.of(2026, 12, 3), StatementCsv.date("03-Dec-2026"))
        assertEquals(LocalDate.of(2026, 12, 3), StatementCsv.date("03/12/2026 14:05"))
        assertEquals(-12_345L, StatementCsv.paise("(₹123.45)"))
        assertEquals(100_000L, StatementCsv.paise("Rs 1,000"))
    }
}
