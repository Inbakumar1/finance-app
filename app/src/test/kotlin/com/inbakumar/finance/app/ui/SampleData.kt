package com.inbakumar.finance.app.ui

import com.inbakumar.finance.app.data.BILL_AUTO
import com.inbakumar.finance.app.data.BILL_MANUAL
import com.inbakumar.finance.app.data.BillEntity
import com.inbakumar.finance.app.data.AccountSummary
import com.inbakumar.finance.app.data.BudgetProgress
import com.inbakumar.finance.app.data.CategoryEntity
import com.inbakumar.finance.app.data.DECISION_PENDING
import com.inbakumar.finance.app.data.DECISION_SAME
import com.inbakumar.finance.app.data.DuplicatePairEntity
import com.inbakumar.finance.app.data.DuplicatePairWithSpends
import com.inbakumar.finance.app.data.ImportEntity
import com.inbakumar.finance.app.data.ORIGIN_IMPORT
import com.inbakumar.finance.app.data.SMS_NOT_UNDERSTOOD
import com.inbakumar.finance.app.data.SmsSeenEntity
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.insights.Insights
import com.inbakumar.finance.core.insights.Subscription
import com.inbakumar.finance.core.rewards.BestCard
import com.inbakumar.finance.core.rewards.RewardRuleLoader
import com.inbakumar.finance.core.insights.MonthTotal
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

    private val month = YearMonth.now(zone)
    private val trend = (5 downTo 0).map { i ->
        MonthTotal(month.minusMonths(i.toLong()), listOf(58_200_00L, 49_900_00, 71_400_00, 52_300_00, 61_200_00, 42_315_00)[5 - i])
    }

    val homeState = HomeState(
        loading = false, transactionCount = 1_234, month = month, monthSpendPaise = 42_315_00, monthSpendCount = 86,
        averagePaise = 58_600_00, percentOfAverage = 72, trend = trend,
        pace = Pace("₹3,200 less than your usual by the 18th", true),
        budgetTotalPaise = 60_000_00, safePerDayPaise = 1_360_00,
        budgets = budgets.rows.take(3).map { BudgetLine(it, maxOf(it.budgetPaise - it.spentPaise, 0) / 12) },
        latest = recent.take(3), accountCount = 4, cashSpendPaise = 1_200_00,
        bills = listOf(bills[0], bills[1], bills[4]), unpaidBills = 3, billsDueSoon = 2, pendingDuplicates = 7,
        lastImport = ImportEntity(1, now - 2 * DAY, 1_300, 1_234, 40, 12, 20, 3, 7),
        moneyInPaise = 1_25_000_00,
    )

    val bestCardState = BestCard.places.first().let { place ->
        val book = RewardRuleLoader.bundledDraft()
        BestCardState(place = place, amountRupees = 1_000, picks = BestCard.rank(book, place, 1_000_00), rulesDate = book.draftDate)
    }

    val subscriptionsState = SubscriptionsState(
        loading = false,
        rows = listOf(
            Subscription("STREAMING CO", 199_00, 199_00, now - 26 * DAY, now + 4 * DAY, 6, priceUp = false),
            Subscription("MUSIC APP", 149_00, 119_00, now - 20 * DAY, now + 10 * DAY, 4, priceUp = true),
            Subscription("CLOUD STORAGE", 130_00, 130_00, now - 12 * DAY, now + 18 * DAY, 3, priceUp = false),
        ),
    )

    val settingsState = SettingsState(allowScreenshots = true, folderName = "Aagaaru for Ilakya", lastSharedMillis = now - 3_600_000)

    private val shares = listOf(
        "Groceries" to 12_400_00L, "Food" to 8_640_00L, "Fuel" to 6_100_00L, "Health" to 5_200_00L,
        "Shopping" to 4_300_00L, "Entertainment" to 2_100_00L, "Misc" to 3_575_00L,
    )

    val expensesState = ExpensesState(
        loading = false, month = month, totalPaise = 42_315_00, count = 86,
        slices = Insights.slices(shares.toMap()),
        shares = shares.sortedByDescending { it.second }.map { (c, v) -> CategoryShare(c, v, (v * 100 / 42_315_00).toInt()) },
        trend = trend, averagePaise = 58_600_00,
    )

    val categoryDetail = CategoryDetailState(
        category = "Groceries", month = month, strip = shares.map { it.first },
        rows = listOf(spend(31, 0, 1_850, "City Grocers", "Groceries"), spend(32, 3, 640, "Fresh Market", "Groceries")),
        totalPaise = 2_490_00,
        trend = trend.map { it.copy(totalPaise = it.totalPaise / 5) }, averagePaise = 11_500_00, allTimePaise = 67_000_00,
    )

    val transactionsState = TransactionsState(loading = false, month = month, rows = recent, spendPaise = 6_549_00)

    val categoriesState = CategoriesState(
        listOf(
            CategoryEntity("Food", null), CategoryEntity("Fuel", null), CategoryEntity("Groceries", null),
            CategoryEntity("Investment", null, counted = false), CategoryEntity("Shopping", null),
        ),
    )

    val accountsState = AccountsState(
        listOf(
            AccountSummary("TESTBANK", "0000", 412, now - DAY, 18_300_00),
            AccountSummary("OTHERBANK", "1111", 96, now - 3 * DAY, 6_250_00),
            AccountSummary("Cash", null, 5, now, 1_200_00),
        ),
    )

    val smsState = SmsState(
        canRead = true, added = 14, duplicates = 31, lastReadMillis = now - 600_000, ignored = 58,
        notUnderstood = listOf(
            SmsSeenEntity(
                smsId = 9, receivedMillis = now - DAY, bank = "Axis Bank", outcome = SMS_NOT_UNDERSTOOD, transactionId = null,
                maskedText = "Rs 450 txn approved on card 9999 ref ••8999",
            ),
        ),
    )

    /** Home with Don's fixed monthly budget set, as in the concept (sample figures only). */
    val homeWithBudget = homeState.copy(monthlyBudgetPaise = 60_000_00)

    val budgetsWithMonthly = budgets.copy(monthlyBudgetPaise = 60_000_00, monthSpendPaise = 42_315_00)

    val addCategories = listOf(
        "Food", "Groceries", "Fuel", "Health", "Shopping", "Travel", "Bills", "Misc",
        "Clothing", "Education", "Entertainment", "Household", "Gift", "Personal care", "Rent", "Utilities",
        "Insurance", "Transport", "Dining", "Electronics", "Books", "Sports", "Charity", "Subscriptions",
        "Repairs", "Fees", "Taxes", "Savings", "Office", "Hobbies", "Pets", "Other",
    )

    val addAccounts = listOf(
        PickAccount("Cash", null), PickAccount("TESTBANK", "1111"), PickAccount("SAMPLE CARD", "2222"), PickAccount("WALLET", null),
    )

    val tagNotes = listOf("Dinner #trip", "#trip tickets", "#tax receipt", "#tea")

    val transactionsToday = transactionsState.copy(quick = QuickFilter.TODAY)
}
