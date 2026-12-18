package com.inbakumar.finance.app.ui

import com.inbakumar.finance.app.data.BILL_AUTO
import com.inbakumar.finance.app.data.BILL_MANUAL
import com.inbakumar.finance.app.data.BillEntity
import com.inbakumar.finance.app.data.BudgetProgress
import com.inbakumar.finance.app.data.DECISION_PENDING
import com.inbakumar.finance.app.data.DECISION_SAME
import com.inbakumar.finance.app.data.DuplicatePairEntity
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.ImportEntity
import com.inbakumar.finance.app.data.ORIGIN_IMPORT
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.report.CategoryChange
import com.inbakumar.finance.core.report.MerchantRise
import com.inbakumar.finance.core.report.MonthReport
import com.inbakumar.finance.core.report.OneOff
import com.inbakumar.finance.core.report.Overrun
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Made-up data for screen tests. No real names, numbers or amounts from Don's backup. */
object SampleData {
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val now = System.currentTimeMillis()
    private const val DAY = 86_400_000L
    private val today = LocalDate.now(zone)

    fun spend(id: Long, daysAgo: Int, rupees: Long, merchant: String, category: String) = TransactionEntity(
        id = id, sourceRow = id.toInt(), timeMillis = now - daysAgo * DAY, amountPaise = rupees * 100,
        currency = "INR", kind = "EXPENSE", rawType = "EXPENSE", bank = "TESTBANK", accountLast4 = "0000",
        merchant = merchant, note = null, category = category, referenceNo = null, fromSms = true, origin = ORIGIN_IMPORT,
    )

    private val recent = listOf(
        spend(1, 0, 240, "Corner Bakery", "Food"),
        spend(2, 1, 1_850, "City Grocers", "Groceries"),
        spend(3, 1, 499, "Stream Box", "Entertainment"),
        spend(4, 2, 3_200, "Fuel Point", "Fuel"),
        spend(5, 3, 760, "Metro Cafe", "Food"),
    )

    fun bill(id: Long, name: String, inDays: Long, rupees: Long?, source: String = BILL_AUTO, active: Boolean = true, paid: Boolean = false) =
        BillEntity(
            id = id, autoKey = if (source == BILL_AUTO) "k$id" else null, name = name, billType = "CREDIT CARD",
            accountLast4 = "0000", amountPaise = rupees?.times(100), intervalMonths = 1,
            dueDay = today.plusDays(inDays).dayOfMonth, nextDueEpochDay = today.plusDays(inDays).toEpochDay(),
            lastPaidDueEpochDay = if (paid) today.minusDays(5).toEpochDay() else null,
            lastPaidAtMillis = if (paid) now - DAY else null, source = source, edited = false, active = active,
            updatedAtMillis = now,
        )

    val bills = listOf(
        bill(1, "Card bill ••0000", -3, 12_480),
        bill(2, "Mobile bill", 0, 599),
        bill(3, "Card bill ••1111", 4, 8_920),
        bill(4, "Rent", 12, 18_000, source = BILL_MANUAL),
        bill(5, "Broadband bill", 26, 1_179, paid = true),
        bill(6, "Policy premium", 40, 22_500, active = false),
    )

    val todayState = TodayState(
        loading = false, transactionCount = 1_234, monthSpendCount = 86, monthSpendPaise = 42_315_00,
        recentSpends = recent,
        lastImport = ImportEntity(1, now - 2 * DAY, 1_300, 1_234, 40, 12, 20, 3, 7),
        pendingDuplicates = 7, nextBill = bills[0],
        pace = Pace("₹3,200 less than your usual by the 18th", true),
    )

    val budgets = BudgetsState(
        rows = listOf(
            BudgetProgress("Food", 8_000_00, 8_640_00, edited = false),
            BudgetProgress("Groceries", 9_500_00, 7_300_00, edited = false),
            BudgetProgress("Fuel", 6_000_00, 3_200_00, edited = true),
            BudgetProgress("Entertainment", 1_500_00, 499_00, edited = false),
        ),
    )

    val review = ReviewState(
        pending = listOf(
            DuplicatePairWithSpends(
                DuplicatePairEntity(id = 11, firstId = 21, secondId = 22, certain = true, origin = ORIGIN_IMPORT),
                spend(21, 4, 1_299, "Online Store", "Shopping"), spend(22, 4, 1_299, "Online Store", "Shopping"),
            ),
            DuplicatePairWithSpends(
                DuplicatePairEntity(id = 12, firstId = 23, secondId = 24, certain = false, decision = DECISION_PENDING, origin = ORIGIN_IMPORT),
                spend(23, 9, 350, "Metro Cafe", "Food"), spend(24, 9, 350, "Metro Cafe", "Food"),
            ),
        ),
        decided = listOf(
            DuplicatePairWithSpends(
                DuplicatePairEntity(id = 13, firstId = 25, secondId = 26, certain = false, decision = DECISION_SAME,
                    decidedAtMillis = now - DAY, origin = ORIGIN_IMPORT),
                spend(25, 12, 2_000, "Fuel Point", "Fuel"), spend(26, 12, 2_000, "Fuel Point", "Fuel"),
            ),
        ),
    )

    val report = ReportState(
        month = YearMonth.now(zone).minusMonths(1), earliest = YearMonth.now(zone).minusMonths(12),
        report = MonthReport(
            month = YearMonth.now(zone).minusMonths(1), isComplete = true, throughDay = 30,
            totalPaise = 61_200_00, typicalTotalPaise = 54_800_00, budgetTotalPaise = 25_000_00,
            overruns = listOf(Overrun("Food", 9_900_00, 8_000_00)),
            rises = listOf(
                CategoryChange("Food", 9_900_00, 7_400_00, listOf(
                    MerchantRise("Metro Cafe", 3_600_00, 1_900_00, 9),
                    MerchantRise("Corner Bakery", 1_700_00, 1_100_00, 12),
                )),
                CategoryChange("Shopping", 7_800_00, 4_100_00, listOf(MerchantRise("Online Store", 5_200_00, 2_300_00, 4))),
            ),
            savings = listOf(CategoryChange("Fuel", 4_100_00, 6_200_00)),
            oneOffs = listOf(OneOff("Furniture House", "Home", 14_999_00, LocalDate.now(zone).minusMonths(1).withDayOfMonth(14))),
            historyMonths = 6,
        ),
    )
}
