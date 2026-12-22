package com.inbakumar.finance.core.importer

import com.inbakumar.finance.core.model.BillNotice
import com.inbakumar.finance.core.model.BillReminder
import com.inbakumar.finance.core.model.CategoryDef
import com.inbakumar.finance.core.model.CategoryRule
import com.inbakumar.finance.core.model.Money
import com.inbakumar.finance.core.model.Transaction
import com.inbakumar.finance.core.model.TxnKind
import java.io.BufferedReader
import java.io.Reader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/**
 * Reads a backup file ("fmt2" export) once, on the phone, into our own model.
 *
 * Layout learned from a real backup (aggregates only, see docs):
 * row 1 is a format marker, row 2 the 53-column header, then sections told apart by
 * `type` (transactions) and `mapping_code` (5 category rules, 10 bill reminders,
 * 6 category list, 8 recurring items, 4 account settings).
 *
 * Privacy: any account field longer than 4 digits is cut to its last 4 before it leaves this class.
 */
class BackupCsvImporter(private val zone: ZoneId = ZoneId.of("Asia/Kolkata")) {

    fun import(source: Reader): BackupImport {
        val rows = SemicolonCsvReader(if (source is BufferedReader) source else BufferedReader(source))
        require(rows.hasNext()) { "Empty file" }
        val marker = rows.next()
        require(marker.any { it.trim() == "fmt2" }) { "Not a supported backup file" }
        require(rows.hasNext()) { "Missing header row" }
        val header = rows.next().map { it.trim() }
        val col = header.withIndex().associate { it.value to it.index }
        for (needed in REQUIRED) require(needed in col) { "Missing column '$needed'" }

        val txns = ArrayList<Transaction>()
        val rules = ArrayList<CategoryRule>()
        val bills = ArrayList<BillReminder>()
        val categories = ArrayList<CategoryDef>()
        val notices = ArrayList<BillNotice>()
        val report = ImportReport.Builder()
        var rowNo = 2

        for (row in rows) {
            rowNo++
            report.records++
            fun f(name: String): String = col[name]?.let { row.getOrNull(it) }?.trim().orEmpty()

            val type = f("type")
            val mapping = f("mapping_code")
            when {
                type.isNotEmpty() -> {
                    val time = parseTime(f("time_in_millis"), f("date"))
                    val amount = Money.parsePaise(f("amount"))
                    when {
                        time == null -> report.skippedNoDate++
                        amount == null -> report.skippedBadAmount++
                        else -> {
                            val rawAccount = f("account")
                            val last4 = maskAccount(rawAccount)
                            if (last4 != null && last4 != rawAccount) report.maskedAccounts++
                            val kind = TxnKind.fromBackupCsv(type)
                            txns += Transaction(
                                sourceRow = rowNo,
                                time = time,
                                // #122: the other app writes refunds and cashback with a minus sign. The kind
                                // already says which way the money went, so money in is kept positive.
                                amountPaise = if (kind in MONEY_IN && amount < 0) -amount else amount,
                                currency = f("currency").takeIf { it.length == 3 && it.all(Char::isLetter) } ?: "INR",
                                kind = kind,
                                rawType = type,
                                bank = f("bank_name").ifEmpty { null },
                                accountLast4 = last4,
                                // #97: bank wording the other app copied into the shop field is cut away.
                                merchant = com.inbakumar.finance.core.names.ShopName.tidy(f("merchant_details")),
                                note = f("note").ifEmpty { null },
                                category = f("category").ifEmpty { null },
                                referenceNo = f("trxn#").ifEmpty { null },
                                fromSms = f("template_id").isNotEmpty(),
                            )
                            if (TxnKind.fromBackupCsv(type) == TxnKind.BILL) {
                                notices += BillNotice(
                                    sourceRow = rowNo,
                                    billType = f("account_type").ifEmpty { "BILL" }.uppercase(),
                                    bank = f("bank_name").ifEmpty { null },
                                    accountLast4 = last4,
                                    amountPaise = amount,
                                    due = validMillis(f("bill_due_time_in_millis")),
                                    paidAt = validMillis(f("bill_paid_time_in_millis")),
                                    amountPaidPaise = Money.parsePaise(f("amount_paid")),
                                    status = f("bill_status"),
                                )
                            }
                            report.typeCounts.merge(type, 1, Int::plus)
                        }
                    }
                }
                mapping == "5" && f("note").isNotEmpty() && f("category").isNotEmpty() -> {
                    val accountName = f("standard_name").ifEmpty { null }
                    if (accountName != null) report.accountMappings++
                    rules += CategoryRule(f("note"), f("category"), accountName)
                }
                mapping == "10" -> {
                    bills += BillReminder(
                        name = f("note").ifEmpty { "Bill" },
                        amountPaise = Money.parsePaise(f("amount")),
                        accountLast4 = maskAccount(f("account")),
                        time = parseTime(f("time_in_millis"), f("date")),
                    )
                }
                // The backup file's category list puts the name in "note", its colour in "category" and its
                // icon in "amount". Reading "category" as the name made colour codes into categories.
                mapping == "6" && categoryListName(f("note"), f("category")) != null -> {
                    categories += CategoryDef(categoryListName(f("note"), f("category"))!!, f("amount").ifEmpty { null })
                }
                else -> report.other++
            }
        }
        return BackupImport(txns, rules, bills, categories, report.build(txns.size, rules.size, bills.size, categories.size), notices)
    }

    private fun validMillis(text: String): Instant? =
        text.toLongOrNull()?.takeIf { it >= MIN_VALID_MILLIS }?.let(Instant::ofEpochMilli)

    private fun parseTime(millis: String, date: String): Instant? {
        millis.toLongOrNull()?.let { if (it >= MIN_VALID_MILLIS) return Instant.ofEpochMilli(it) }
        for (fmt in DATE_FORMATS) {
            try {
                val d = LocalDate.parse(date, fmt)
                if (d.year >= 2000) return d.atStartOfDay(zone).toInstant()
            } catch (_: Exception) { }
        }
        return null
    }

    companion object {
        private val COLOUR_CODE = Regex("""-?\d+|sBGColor\d*|CategoryColor\w*""")

        /** True for the backup file's colour values ("-11534436", "sBGColor16", "CategoryColorBills"), never a name. */
        fun isColourCode(text: String): Boolean = COLOUR_CODE.matches(text.trim())

        /** The category's name from a category-list row: the note, or the old layout's category column. */
        fun categoryListName(note: String, category: String): String? = when {
            note.isNotBlank() && !isColourCode(note) -> note.trim()
            category.isNotBlank() && !isColourCode(category) -> category.trim()
            else -> null
        }

        private val MONEY_IN = setOf(TxnKind.REFUND, TxnKind.CASHBACK, TxnKind.INCOME, TxnKind.WALLET_IN)
        private val REQUIRED = listOf("date", "note", "category", "amount", "account", "type", "mapping_code", "time_in_millis")

        /** The other app writes 0 for unknown times, which shows as 1970. Anything before 2000 is treated as missing. */
        private const val MIN_VALID_MILLIS = 946_684_800_000L

        private val DATE_FORMATS: List<DateTimeFormatter> = listOf("d-MMM-yyyy", "d-MMMM-yyyy", "d-MMM-yy", "d-MMMM-yy").map {
            DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(it).toFormatter(Locale.ENGLISH)
        }

        /** Keeps only the last 4 digits of a numeric account; short names like "Wallet" pass through unchanged. */
        fun maskAccount(raw: String): String? {
            val t = raw.trim()
            if (t.isEmpty()) return null
            val digits = t.filter(Char::isDigit)
            return if (digits.length > 4) digits.takeLast(4) else t
        }
    }
}

data class BackupImport(
    val transactions: List<Transaction>,
    val categoryRules: List<CategoryRule>,
    val billReminders: List<BillReminder>,
    val categories: List<CategoryDef>,
    val report: ImportReport,
    /** Bill notices from SMS, with due dates; the source for bill reminders. */
    val billNotices: List<BillNotice> = emptyList(),
)

data class ImportReport(
    val records: Int,
    val transactions: Int,
    val categoryRules: Int,
    val accountMappings: Int,
    val billReminders: Int,
    val categories: Int,
    val skippedNoDate: Int,
    val skippedBadAmount: Int,
    val maskedAccounts: Int,
    val other: Int,
    val typeCounts: Map<String, Int>,
) {
    internal class Builder {
        var records = 0
        var accountMappings = 0
        var skippedNoDate = 0
        var skippedBadAmount = 0
        var maskedAccounts = 0
        var other = 0
        val typeCounts = sortedMapOf<String, Int>()
        fun build(t: Int, r: Int, b: Int, bu: Int) = ImportReport(
            records, t, r, accountMappings, b, bu, skippedNoDate, skippedBadAmount, maskedAccounts, other, typeCounts.toMap(),
        )
    }
}
