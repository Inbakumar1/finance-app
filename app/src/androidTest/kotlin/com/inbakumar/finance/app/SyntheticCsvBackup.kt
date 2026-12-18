package com.inbakumar.finance.app

import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.random.Random

/**
 * Writes a made-up backup file with the same shape as a real 10-year backup: about 17,000
 * records in one 53-column file, sections for rules, reminders, categories and settings,
 * multi-line fields, negative and zero amounts, blank categories, odd currencies, 1970 times,
 * repeated reference numbers and near-duplicate spends. Every name and number is invented;
 * only the counts follow the aggregate profile of a real backup.
 */
object SyntheticCsvBackup {
    private val header = listOf(
        "date", "note", "category", "amount", "currency", "bank_name", "account", "merchant_details", "bill_status",
        "mapping_code", "month", "day", "year", "time_in_millis", "expense_frequency", "lat", "lng", "sms_time_stamp",
        "template_id", "s_flag", "u_flag", "id", "m_flag", "n_flag", "type", "amount_paid", "bill_paid_time_in_millis",
        "template_id_bill_info", "template_id_bill_paid", "paid_transaction_id", "bill_generate_time_in_millis",
        "bill_due_time_in_millis", "account_type", "city", "sms_id", "ack_template_id", "standard_name", "walletbalance",
        "ackTimestamp", "trxn#", "is_m", "is_c", "mid", "pn", "oid", "rtm", "s2", "is_reim", "ti", "st", "pd", "img", "hps",
    )
    private val col = header.withIndex().associate { it.value to it.index }

    private val types = listOf(
        "EXPENSE" to 8700, "WALLET TRANSFER IN" to 1100, "TRANSFER" to 950, "PAYMENT RECEIPT" to 600,
        "WALLET EXPENSE" to 550, "Credit Card Payment" to 300, "WALLET RECHARGE" to 350, "REFUND" to 150,
        "ATMWDL" to 150, "INCOME" to 120, "CASHRCVD" to 60, "CASHBACK" to 40, "Cash Transfer Income" to 1,
        "Cash Transfer" to 1, "Unknown Income" to 1,
    )
    private val banks = listOf("ALPHA BANK", "BETA BANK", "GAMMA CARD", "DELTA BANK", "EPSILON WALLET", "ZETA BANK",
        "ETA PAYMENTS BANK LIMITED OF TESTLAND", "THETA BANK", "IOTA BANK", "KAPPA CARD")
    private val categories = (1..50).map { "Category $it" } + "A rather long category"
    private val billGroups = listOf(
        "CREDIT CARD" to 62, "CREDIT CARD" to 62, "CREDIT CARD" to 62, "CREDIT CARD" to 62, "CREDIT CARD" to 62,
        "CREDIT CARD" to 62, "CREDIT CARD" to 62, "CREDIT CARD" to 60, "AUTOPAY" to 90, "MOBILE BILL" to 40,
        "E-MANDATE" to 30, "DTH BILL" to 30, "EMI" to 25, "BLACK BILL" to 20, "POLICY" to 10,
    )
    private val dateText = DateTimeFormatter.ofPattern("d-MMM-yyyy", Locale.ENGLISH)

    /** Returns the number of transaction records written. */
    fun write(file: File, today: LocalDate, zone: ZoneId = ZoneId.of("Asia/Kolkata"), seed: Int = 7): Int {
        val rnd = Random(seed)
        val start = LocalDate.of(2017, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.atStartOfDay(zone).toInstant().toEpochMilli()
        var txns = 0
        file.bufferedWriter(Charsets.UTF_8).use { out ->
            fun row(values: Map<String, String>) {
                val cells = Array(header.size) { "" }
                values.forEach { (k, v) -> cells[col.getValue(k)] = v }
                out.write(cells.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" })
                out.write("\n")
            }
            out.write((listOf("1797387004000", "false", "true", "false", "fmt2", "", "", "", "", "7") + List(43) { "" })
                .joinToString(";") { "\"$it\"" } + "\n")
            out.write(header.joinToString(";") { "\"$it\"" } + "\n")

            fun account(i: Int) = if (i % 3 == 0) "Wallet" else "5${(1000 + i % 9000)}0000${(1000 + i % 37)}"
            fun merchant(n: Int): String = when {
                n % 7 == 0 -> "MADE UP SHOP $n\nSecond line of the made-up address\nCITY ${n % 40}"
                n % 997 == 0 -> "VERY LONG MERCHANT TEXT ".repeat(38)
                else -> "MADE UP SHOP ${n % 600}"
            }
            var n = 0
            var lastTime = 0L
            var lastAccount = ""
            var lastAmount = ""
            for ((type, count) in types) repeat(count) {
                n++
                val nearDuplicate = n % 120 == 0 && type == "EXPENSE"
                val time = if (nearDuplicate) lastTime + 4 * 60_000 else start + (rnd.nextDouble() * (end - start)).toLong()
                val amount = when {
                    nearDuplicate -> lastAmount
                    n % 71 == 0 -> "-${rnd.nextInt(10, 100_000)}.0"
                    n % 1500 == 0 -> "0.0"
                    n % 400 == 0 -> "1,390,000.00"
                    else -> "%.2f".format(Locale.ENGLISH, rnd.nextInt(100, 500_000) / 100.0)
                }
                val acc = if (nearDuplicate) lastAccount else account(n)
                val noTime = n % 53 == 0
                row(
                    mapOf(
                        "date" to dateText.format(java.time.Instant.ofEpochMilli(time).atZone(zone).toLocalDate()),
                        "note" to "Made-up note $n" + if (n % 9 == 0) " with extra words to make it longer".repeat(3) else "",
                        "category" to if (n % 14 == 0) "" else categories[n % categories.size],
                        "amount" to amount,
                        "currency" to when (n) { 11, 22, 33 -> ""; 44, 55 -> "USD"; 66, 77 -> "by"; else -> "INR" },
                        "bank_name" to banks[n % banks.size],
                        "account" to acc,
                        "merchant_details" to merchant(n),
                        "mapping_code" to "0",
                        "time_in_millis" to if (noTime) "0" else time.toString(),
                        "template_id" to if (n % 50 == 0) "" else (10_000 + n % 364).toString(),
                        "type" to type,
                        "trxn#" to if (n % 2 == 0) "" else "REF${if (n % 15 == 1) 1 else n}",
                        "account_type" to if (acc == "Wallet") "WALLET" else "BANK",
                    ),
                )
                lastTime = time; lastAccount = acc; lastAmount = amount
                txns++
            }
            // Bill notices: one group per card or service, roughly monthly, ending near today.
            billGroups.forEachIndexed { g, (accountType, count) ->
                val bank = banks[g % banks.size]
                val last = "4${100 + g}${(g * 7) % 10}"
                repeat(count) { k ->
                    n++
                    val due = today.minusMonths((count - k).toLong()).withDayOfMonth(5 + g)
                    val dueMillis = due.atStartOfDay(zone).toInstant().toEpochMilli()
                    val status = when { k % 7 == 3 -> "3"; k == 1 -> "4"; else -> "5" }
                    row(
                        mapOf(
                            "date" to dateText.format(due.minusDays(15)),
                            "note" to "$accountType bill",
                            "category" to "Bills",
                            "amount" to "%.2f".format(Locale.ENGLISH, rnd.nextInt(10_000, 9_000_000) / 100.0),
                            "currency" to "INR",
                            "bank_name" to bank,
                            "account" to "53210000$last",
                            "bill_status" to status,
                            "mapping_code" to "0",
                            "time_in_millis" to due.minusDays(15).atStartOfDay(zone).toInstant().toEpochMilli().toString(),
                            "template_id" to "20${g}0",
                            "type" to if (g == 9 || g == 10) "BANK BILL" else "BILL",
                            "bill_due_time_in_millis" to dueMillis.toString(),
                            "bill_paid_time_in_millis" to if (status == "5") (dueMillis - 86_400_000L).toString() else "",
                            "amount_paid" to if (status == "5") "100.00" else "",
                            "account_type" to accountType,
                        ),
                    )
                    txns++
                }
            }
            repeat(3000) { i ->
                row(
                    mapOf(
                        "note" to "MADE UP SHOP ${if (i < 28) i + 1 else i}",
                        "category" to categories[(i * 7) % categories.size],
                        "mapping_code" to "5",
                        "standard_name" to if (i < 133) "Account name $i" else "",
                    ),
                )
            }
            repeat(140) { i ->
                row(
                    mapOf(
                        "note" to "Budget history $i", "amount" to "${i * 100}", "account" to "77770000${1000 + i}",
                        "mapping_code" to "10", "time_in_millis" to (end - i * 86_400_000L).toString(),
                    ),
                )
            }
            repeat(44) { i -> row(mapOf("category" to categories[i % 42], "amount" to "icon_$i", "mapping_code" to "6")) }
            repeat(66) { i -> row(mapOf("note" to "Recurring $i", "amount" to "${i * 10}", "mapping_code" to "8")) }
            repeat(75) { i -> row(mapOf("account" to "Setting $i", "mapping_code" to "4", "walletbalance" to "$i")) }
        }
        return txns
    }
}
