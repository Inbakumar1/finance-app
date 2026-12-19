package com.inbakumar.finance.core

import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.importer.BackupCsvImporter
import com.inbakumar.finance.core.importer.SemicolonCsvReader
import com.inbakumar.finance.core.model.Money
import com.inbakumar.finance.core.model.TxnKind
import java.io.File
import java.io.StringReader
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BackupCsvImporterTest {
    private val fixture = File(System.getProperty("fixtures.dir"), "backup-csv/synthetic-backup.csv")
    private val result = fixture.reader(Charsets.UTF_8).use { BackupCsvImporter().import(it) }

    @Test fun `sorts records into their sections`() {
        val r = result.report
        assertEquals(14, r.records)
        assertEquals(7, r.transactions)
        assertEquals(2, r.categoryRules)
        assertEquals(1, r.accountMappings)
        assertEquals(1, r.billReminders)
        assertEquals(1, r.categories)
        assertEquals(1, r.skippedNoDate)
        assertEquals(1, r.skippedBadAmount)
        assertEquals(1, r.other)
    }

    @Test fun `never keeps more than the last 4 digits of an account`() {
        val accounts = result.transactions.mapNotNull { it.accountLast4 } + result.billReminders.mapNotNull { it.accountLast4 }
        assertTrue(accounts.all { it.length <= 4 }, "accounts: $accounts")
        assertEquals("4444", result.transactions.first().accountLast4)
        assertEquals("6666", result.billReminders.single().accountLast4)
        assertTrue(result.report.maskedAccounts >= 1)
    }

    @Test fun `falls back to the date text when the time is 1970`() {
        val old = result.transactions.single { it.note == "OLD SHOP" }
        assertEquals(LocalDate.of(2024, 3, 5), old.time.atZone(ZoneId.of("Asia/Kolkata")).toLocalDate())
        assertEquals(9950, old.amountPaise)
    }

    @Test fun `keeps multi-line notes, quotes and thousands separators`() {
        val t = result.transactions.single { it.category == "Shopping" }
        assertEquals("Line one\nsaid \"hello\"", t.note)
        assertEquals(149_900, t.amountPaise)
    }

    @Test fun `maps the other app types`() {
        assertEquals(TxnKind.TRANSFER, result.transactions.single { it.note == "SELF" }.kind)
        assertTrue(result.transactions.first().fromSms)
    }

    @Test fun `finds the double cafe entry but not two metro rides with different references`() {
        val pairs = DuplicateDetector().findPairs(result.transactions)
        assertEquals(1, pairs.size)
        assertEquals("SYNTHETIC CAFE", pairs.single().first.note)
        assertEquals(false, pairs.single().certain)
    }

    @Test fun `rejects files that are not backup files`() {
        assertFailsWith<IllegalArgumentException> { BackupCsvImporter().import(StringReader("a;b\n1;2\n")) }
    }

    @Test fun `csv reader handles escaped quotes and a missing final newline`() {
        val rows = SemicolonCsvReader(StringReader("\"a\";\"b\"\"c\"\n\"x\";\"y\"")).asSequence().toList()
        assertEquals(listOf(listOf("a", "b\"c"), listOf("x", "y")), rows)
    }

    @Test fun `money parses to paise`() {
        assertEquals(12_345, Money.parsePaise("123.45"))
        assertEquals(-4_500, Money.parsePaise("-45"))
        assertEquals(null, Money.parsePaise("abc"))
        assertEquals("₹1,499.00", Money.format(149_900))
        assertEquals("₹0.05", Money.format(5))
        assertEquals("₹999.00", Money.format(99_900))
        assertEquals("₹42,315.00", Money.format(4_231_500))
        assertEquals("₹1,23,456.50", Money.format(12_345_650))
        assertEquals("₹1,00,00,000.00", Money.format(1_000_000_000))
        assertEquals("-₹2,500.00", Money.format(-250_000))
    }

    @Test fun `category list takes the name from note, never the colour code`() {
        val c = result.categories.single()
        assertEquals("Food", c.name)
        assertEquals("ICONLIB63", c.iconKey)
        assertTrue(BackupCsvImporter.isColourCode("-11534436"))
        assertTrue(BackupCsvImporter.isColourCode("sBGColor16"))
        assertTrue(BackupCsvImporter.isColourCode("CategoryColorBills"))
        assertEquals(null, BackupCsvImporter.categoryListName("", "-18331"))
        assertEquals("Gift", BackupCsvImporter.categoryListName("Gift", "-14423041"))
        assertEquals("Food", BackupCsvImporter.categoryListName("", "Food"))
    }
}
