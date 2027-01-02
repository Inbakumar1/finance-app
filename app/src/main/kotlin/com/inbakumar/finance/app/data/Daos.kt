package com.inbakumar.finance.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * Leaves out spends in categories Don switched off with "Counted in reports". Used by every total,
 * chart, budget and report; lists of transactions still show them.
 */
const val COUNTED_ONLY =
    " AND COALESCE(NULLIF(TRIM(category), ''), 'Uncategorised') NOT IN (SELECT name FROM categories WHERE counted = 0) "

/** A spend's category as budgets and charts name it. */
const val CATEGORY_OR_UNCATEGORISED = "COALESCE(NULLIF(TRIM(category), ''), 'Uncategorised')"

/**
 * A spend's Regular/Exceptional class: Don's own choice, then the shop's rule, then the category's,
 * else Unclassified. Matches Regularity.resolve in core.
 */
const val REGULARITY_SQL =
    "COALESCE(transactions.regularityOwn, " +
        "(SELECT r.regularity FROM class_rules r WHERE r.merchantKey = LOWER(TRIM(transactions.merchant))), " +
        "(SELECT c.regularity FROM categories c WHERE c.name = COALESCE(NULLIF(TRIM(transactions.category), ''), 'Uncategorised')), " +
        "'UNCLASSIFIED')"

@Dao
interface TransactionDao {
    @Query("SELECT note FROM transactions WHERE note LIKE '%#%' ORDER BY timeMillis DESC LIMIT :limit")
    suspend fun notesWithTags(limit: Int): List<String>

    @Insert suspend fun insertAll(rows: List<TransactionEntity>): List<Long>

    @Query("DELETE FROM transactions WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    @Query("SELECT COUNT(*) FROM transactions WHERE excluded = 0")
    fun count(): Flow<Int>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY,
    )
    fun spendBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<SpendTotal>

    @Query("SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) ORDER BY timeMillis DESC LIMIT :limit")
    fun recentSpends(spendKinds: List<String>, limit: Int): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY,
    )
    suspend fun spendsBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** B5 (1.1.1): spends that are not Exceptional (by Don, the shop or the category), for budgets from history. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY + " AND " + REGULARITY_SQL + " != 'EXCEPTIONAL'",
    )
    suspend fun usualSpendsBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** P6 (1.2.0): shops with spends but no category since [fromMillis], most spends first. */
    @Query(
        "SELECT TRIM(merchant) AS merchant, COUNT(*) AS count FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND merchant IS NOT NULL AND TRIM(merchant) != '' AND (category IS NULL OR TRIM(category) = '' OR category = 'Uncategorised') " +
            "AND timeMillis >= :fromMillis GROUP BY LOWER(TRIM(merchant)) ORDER BY count DESC LIMIT :limit",
    )
    suspend fun uncategorisedShops(spendKinds: List<String>, fromMillis: Long, limit: Int): List<MerchantCount>

    /** P6 (1.2.0): every shop name on spends since [fromMillis]. */
    @Query("SELECT DISTINCT TRIM(merchant) FROM transactions WHERE kind IN (:spendKinds) AND merchant IS NOT NULL AND TRIM(merchant) != '' AND timeMillis >= :fromMillis LIMIT 1000")
    suspend fun shopNamesSince(spendKinds: List<String>, fromMillis: Long): List<String>

    /** P6 (1.2.0): the spends at one shop, with their category and name, for Undo. */
    @Query("SELECT id, category, merchant FROM transactions WHERE kind IN (:spendKinds) AND merchant IS NOT NULL AND LOWER(TRIM(merchant)) = :key")
    suspend fun atShop(key: String, spendKinds: List<String>): List<ShopEntry>

    @Query("UPDATE transactions SET merchant = :merchant WHERE id = :id")
    suspend fun setMerchant(id: Long, merchant: String?)

    /** P16, P22 (1.2.0): entries of some kinds since [fromMillis], counted ones only. */
    @Query("SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:kinds) AND timeMillis >= :fromMillis ORDER BY timeMillis")
    suspend fun kindsSince(kinds: List<String>, fromMillis: Long): List<TransactionEntity>

    /** E4 (1.1.1): every spend at one shop moves to Don's category for it. */
    @Query("UPDATE transactions SET category = :category WHERE kind IN (:spendKinds) AND merchant IS NOT NULL AND LOWER(TRIM(merchant)) = :key")
    suspend fun setShopCategory(key: String, category: String, spendKinds: List<String>): Int

    /** Spend per budget category; blank categories count as "Uncategorised", as in BudgetPlanner. */
    @Query(
        "SELECT COALESCE(NULLIF(TRIM(category), ''), 'Uncategorised') AS category, SUM(amountPaise) AS totalPaise " +
            "FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY + "GROUP BY 1",
    )
    fun spendByCategory(spendKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<List<CategorySpend>>

    @Query(
        "SELECT COALESCE(NULLIF(TRIM(category), ''), 'Uncategorised') AS category, SUM(amountPaise) AS totalPaise " +
            "FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY + "GROUP BY 1",
    )
    suspend fun spendByCategoryNow(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<CategorySpend>

    /** When the oldest counted spend happened, or null with none. Sets how far back the report can go. */
    @Query("SELECT MIN(timeMillis) FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds)")
    suspend fun oldestSpendMillis(spendKinds: List<String>): Long?

    @Query("UPDATE transactions SET excluded = :excluded WHERE id = :id")
    suspend fun setExcluded(id: Long, excluded: Boolean)

    /** Counted spends for charts: time, amount and category only. */
    @Query(
        "SELECT timeMillis, amountPaise, " + CATEGORY_OR_UNCATEGORISED + " AS category FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY,
    )
    suspend fun spendRows(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<SpendRow>

    /** One category's spends for its trend, counted or not (Don is looking at that category). */
    @Query(
        "SELECT timeMillis, amountPaise, " + CATEGORY_OR_UNCATEGORISED + " AS category FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND " + CATEGORY_OR_UNCATEGORISED + " = :category " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis",
    )
    suspend fun categorySpendRows(spendKinds: List<String>, category: String, fromMillis: Long, toMillis: Long): List<SpendRow>

    /** Every money movement in a time span, newest first. Bill notices are reminders, not money, so they are left out. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind != 'BILL' " +
            "AND timeMillis >= :fromMillis AND timeMillis < :toMillis ORDER BY timeMillis DESC",
    )
    fun listBetween(fromMillis: Long, toMillis: Long): Flow<List<TransactionEntity>>

    /** Every transaction (or one month's), oldest first, for the CSV export. Rows marked as duplicates are left out. */
    @Query("SELECT * FROM transactions WHERE excluded = 0 AND timeMillis >= :fromMillis AND timeMillis < :toMillis ORDER BY timeMillis")
    suspend fun exportBetween(fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /**
     * Finds rows across all of Don's history, newest first: by merchant, category, note or bank
     * (blank [text] matches all), within the dates, card, category and amount he filtered on.
     * A null filter is left out.
     */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind != 'BILL' AND (:text = '' OR " +
            "merchant LIKE '%' || :text || '%' OR category LIKE '%' || :text || '%' OR " +
            "note LIKE '%' || :text || '%' OR bank LIKE '%' || :text || '%') " +
            "AND (:fromMillis IS NULL OR timeMillis >= :fromMillis) AND (:toMillis IS NULL OR timeMillis < :toMillis) " +
            "AND (:last4 IS NULL OR accountLast4 = :last4) " +
            "AND (:category IS NULL OR " + CATEGORY_OR_UNCATEGORISED + " = :category) " +
            "AND (:minPaise IS NULL OR amountPaise >= :minPaise) AND (:maxPaise IS NULL OR amountPaise <= :maxPaise) " +
            "ORDER BY timeMillis DESC LIMIT :limit",
    )
    fun search(
        text: String,
        fromMillis: Long?,
        toMillis: Long?,
        last4: String?,
        category: String?,
        minPaise: Long?,
        maxPaise: Long?,
        limit: Int,
    ): Flow<List<TransactionEntity>>

    /** Each category with how many entries use it, for the picker's most-used-first order. */
    @Query(
        "SELECT TRIM(category) AS category, COUNT(*) AS uses FROM transactions WHERE excluded = 0 " +
            "AND category IS NOT NULL AND TRIM(category) != '' GROUP BY TRIM(category)",
    )
    fun categoryUses(): Flow<List<CategoryUse>>

    /** One month's counted spends by Regular/Exceptional class. */
    @Query(
        "SELECT " + REGULARITY_SQL + " AS regularity, SUM(amountPaise) AS totalPaise, COUNT(*) AS count FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY +
            "GROUP BY 1",
    )
    fun classTotals(spendKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<List<ClassTotal>>

    @Query(
        "SELECT " + REGULARITY_SQL + " AS regularity, SUM(amountPaise) AS totalPaise, COUNT(*) AS count FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY +
            "GROUP BY 1",
    )
    suspend fun classTotalsNow(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<ClassTotal>

    /**
     * Counted spends and money in from [fromMillis] on, each with its Regular or Exceptional class,
     * for the summary screen and the PDF report (#84, #93).
     */
    @Query(
        "SELECT timeMillis, amountPaise, kind, category, merchant, " + REGULARITY_SQL + " AS regularity FROM transactions " +
            "WHERE excluded = 0 AND timeMillis >= :fromMillis AND ((kind IN (:spendKinds)" + COUNTED_ONLY + ") OR kind IN (:inKinds))",
    )
    suspend fun summaryRows(spendKinds: List<String>, inKinds: List<String>, fromMillis: Long): List<SummaryRow>

    /** Money in from [fromMillis] up to [toMillis], newest first, for the money-in screen (S35). */
    @Query("SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:inKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis ORDER BY timeMillis DESC")
    fun moneyInRows(inKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<List<TransactionEntity>>

    @Query("UPDATE transactions SET regularityOwn = :regularity WHERE id = :id")
    suspend fun setRegularityOwn(id: Long, regularity: String?)

    /** Spends paid to a payee Don marked as his own or family's become transfers. Returns how many changed. */
    @Query(
        "UPDATE transactions SET kind = 'TRANSFER' WHERE kind IN (:spendKinds) AND (" +
            "(merchant IS NOT NULL AND LOWER(TRIM(merchant)) IN (SELECT payeeKey FROM payee_rules))" +
            ")",
    )
    suspend fun applyPayeeRules(spendKinds: List<String>): Int

    /** P8, P16a (1.1): the entries the loan and investment rules look at or may have changed. */
    @Query("SELECT * FROM transactions WHERE excluded = 0 AND kind IN ('EXPENSE', 'LOAN_EMI', 'INVESTED', 'TRANSFER')")
    suspend fun autoKindRows(): List<TransactionEntity>

    /** 1.1 (P14): every shop name among spends, as the class rules key them. */
    @Query("SELECT DISTINCT LOWER(TRIM(merchant)) FROM transactions WHERE merchant IS NOT NULL AND TRIM(merchant) != '' AND kind IN (:kinds)")
    suspend fun shopKeys(kinds: List<String>): List<String>

    /**
     * An SMS spend of the same amount, within the duplicate window, from another of Don's accounts:
     * when money comes in to one account just as it left another, that was a transfer between them.
     */
    @Query(
        "SELECT id FROM transactions WHERE origin = 'sms' AND amountPaise = :amountPaise AND kind IN (:spendKinds) " +
            "AND timeMillis BETWEEN :timeMillis - $DUPLICATE_WINDOW_MS AND :timeMillis + $DUPLICATE_WINDOW_MS " +
            "AND accountLast4 IS NOT NULL AND accountLast4 != :last4 LIMIT 1",
    )
    suspend fun spendFromOtherAccount(amountPaise: Long, spendKinds: List<String>, timeMillis: Long, last4: String): Long?

    @Query("UPDATE transactions SET kind = 'TRANSFER' WHERE id = :id")
    suspend fun markTransfer(id: Long)

    @Query("UPDATE transactions SET kind = :kind WHERE id = :id")
    suspend fun setKind(id: Long, kind: String)

    /** Earlier spends with a category, newest first, for category suggestions and Add's fill-in (#106, #107). */
    @Query(
        "SELECT merchant, category, amountPaise, timeMillis, bank, accountLast4 FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis " +
            "AND category IS NOT NULL AND TRIM(category) != '' ORDER BY timeMillis DESC LIMIT :limit",
    )
    suspend fun history(spendKinds: List<String>, fromMillis: Long, limit: Int): List<HistoryRow>

    /** #116: cash taken out at ATMs since [fromMillis]. */
    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM transactions WHERE excluded = 0 AND kind = :atmKind AND timeMillis >= :fromMillis")
    suspend fun withdrawnSince(atmKind: String, fromMillis: Long): Long

    /** #116: spends paid in cash since [fromMillis]. */
    @Query(
        "SELECT COALESCE(SUM(amountPaise), 0) FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND LOWER(TRIM(bank)) = 'cash' AND timeMillis >= :fromMillis",
    )
    suspend fun cashSpentSince(spendKinds: List<String>, fromMillis: Long): Long

    /** Every entry's id, shop and note, for the one-time shop name clean-up (#97). */
    @Query("SELECT id, merchant, note FROM transactions WHERE merchant IS NOT NULL")
    suspend fun shopFields(): List<ShopField>

    @Query("UPDATE transactions SET merchant = :merchant, note = :note WHERE id = :id")
    suspend fun setShop(id: Long, merchant: String?, note: String?)

    /** Renames a shop on every entry that has it (#97 Rename); returns how many changed. */
    @Query("UPDATE transactions SET merchant = :newName WHERE LOWER(TRIM(merchant)) = :oldKey")
    suspend fun renameShop(oldKey: String, newName: String): Int

    /** Spends on one card or account (by its last digits) from [sinceMillis] on, for Best card's cycle. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) AND accountLast4 IS NOT NULL " +
            "AND SUBSTR(accountLast4, -LENGTH(:last4)) = :last4 AND timeMillis >= :sinceMillis ORDER BY timeMillis",
    )
    suspend fun onAccountSince(spendKinds: List<String>, last4: String, sinceMillis: Long): List<TransactionEntity>

    /** Entries from [sinceMillis] on, for the Questions card (#76). */
    @Query("SELECT * FROM transactions WHERE excluded = 0 AND timeMillis >= :sinceMillis")
    suspend fun since(sinceMillis: Long): List<TransactionEntity>

    /** Each counted spend's category and amount from [sinceMillis] on, for what a usual spend is. */
    @Query(
        "SELECT TRIM(category) AS category, amountPaise FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND category IS NOT NULL AND TRIM(category) != '' AND timeMillis >= :sinceMillis",
    )
    suspend fun categoryAmounts(spendKinds: List<String>, sinceMillis: Long): List<CategoryAmount>

    /** Spends at one shop that have no real category yet. */
    @Query(
        "SELECT id FROM transactions WHERE LOWER(TRIM(merchant)) = :shopKey AND kind IN (:spendKinds) AND (category IS NULL " +
            "OR LOWER(TRIM(category)) IN ('', 'uncategorised', 'uncategorized', 'misc', 'miscellaneous', 'others', 'other'))",
    )
    suspend fun uncategorisedAtShop(shopKey: String, spendKinds: List<String>): List<Long>

    /** The last digits of every card and account Don's entries name: his own accounts. */
    @Query("SELECT DISTINCT accountLast4 FROM transactions WHERE accountLast4 IS NOT NULL AND LENGTH(accountLast4) >= 3")
    suspend fun ownLast4(): List<String>

    /** Spends over a span for the app comparison, every origin, with their state. */
    @Query(
        "SELECT * FROM transactions WHERE kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis " +
            "ORDER BY timeMillis DESC",
    )
    suspend fun allSpendsBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** When the newest SMS spend or money movement was saved; for the health banner. */
    @Query("SELECT MAX(timeMillis) FROM transactions WHERE origin = 'sms'")
    fun latestSmsMillis(): Flow<Long?>

    /** One category's spends in a time span, newest first. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) AND " + CATEGORY_OR_UNCATEGORISED +
            " = :category AND timeMillis >= :fromMillis AND timeMillis < :toMillis ORDER BY timeMillis DESC",
    )
    fun inCategory(spendKinds: List<String>, category: String, fromMillis: Long, toMillis: Long): Flow<List<TransactionEntity>>

    /**
     * Each account or card (by its last 4 digits) used since [activeSinceMillis], plus cash, most
     * spent this month first. Old cards and one-off UPI handles are left out: Don's backup names
     * 82 of them, of which 12 were used in the last 90 days.
     */
    @Query(
        "SELECT bank, accountLast4, COUNT(*) AS count, MAX(timeMillis) AS lastMillis, " +
            "SUM(CASE WHEN kind IN (:spendKinds) AND timeMillis >= :monthStartMillis THEN amountPaise ELSE 0 END) AS monthSpendPaise " +
            "FROM transactions WHERE excluded = 0 AND kind != 'BILL' AND (accountLast4 IS NOT NULL OR bank = 'Cash') " +
            "GROUP BY bank, accountLast4 HAVING MAX(timeMillis) >= :activeSinceMillis ORDER BY monthSpendPaise DESC, count DESC",
    )
    fun accounts(spendKinds: List<String>, monthStartMillis: Long, activeSinceMillis: Long): Flow<List<AccountSummary>>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun get(id: Long): TransactionEntity?

    @Query("UPDATE transactions SET category = :category WHERE id = :id")
    suspend fun setCategory(id: Long, category: String?)

    @androidx.room.Update suspend fun update(row: TransactionEntity)

    @Insert suspend fun insert(row: TransactionEntity): Long

    /**
     * Counts transactions that look like the same money as an SMS: same amount and direction,
     * within the duplicate window (10 minutes), and the same last digits when both have them.
     * imported rows come from the same SMS, so this keeps an SMS spend from being counted twice.
     */
    @Query(
        "SELECT COUNT(*) FROM transactions WHERE amountPaise = :amountPaise AND kind IN (:kinds) " +
            "AND timeMillis BETWEEN :timeMillis - $DUPLICATE_WINDOW_MS AND :timeMillis + $DUPLICATE_WINDOW_MS " +
            "AND (accountLast4 IS NULL OR :last4 IS NULL OR accountLast4 = :last4 " +
            "OR accountLast4 LIKE '%' || :last4 OR :last4 LIKE '%' || accountLast4) " +
            // Two bank references that differ are two payments, even for the same amount.
            "AND (referenceNo IS NULL OR :ref IS NULL OR referenceNo = :ref)",
    )
    suspend fun sameMoney(amountPaise: Long, kinds: List<String>, timeMillis: Long, last4: String?, ref: String?): Int

    /** 1.1.1 (R3): the entries [sameMoney] counts, so a second bank SMS can be told from the same money seen twice. */
    @Query(
        "SELECT * FROM transactions WHERE amountPaise = :amountPaise AND kind IN (:kinds) " +
            "AND timeMillis BETWEEN :timeMillis - $DUPLICATE_WINDOW_MS AND :timeMillis + $DUPLICATE_WINDOW_MS " +
            "AND (accountLast4 IS NULL OR :last4 IS NULL OR accountLast4 = :last4 " +
            "OR accountLast4 LIKE '%' || :last4 OR :last4 LIKE '%' || accountLast4) " +
            "AND (referenceNo IS NULL OR :ref IS NULL OR referenceNo = :ref)",
    )
    suspend fun sameMoneyRows(amountPaise: Long, kinds: List<String>, timeMillis: Long, last4: String?, ref: String?): List<TransactionEntity>

    /** 1.1.1 (R1): entries in another currency, waiting for their rupee value. */
    @Query("SELECT * FROM transactions WHERE currency != 'INR' AND kind = 'OTHER' ORDER BY timeMillis DESC LIMIT 50")
    suspend fun foreignWaiting(): List<TransactionEntity>

    /** #109: the spend Don typed himself that an SMS turned out to be, with the name he gave it. */
    @Query(
        "SELECT merchant FROM transactions WHERE origin = 'manual' AND merchant IS NOT NULL AND amountPaise = :amountPaise " +
            "AND kind IN (:kinds) AND timeMillis BETWEEN :timeMillis - $DUPLICATE_WINDOW_MS AND :timeMillis + $DUPLICATE_WINDOW_MS LIMIT 1",
    )
    suspend fun typedNameFor(amountPaise: Long, kinds: List<String>, timeMillis: Long): String?

    @Query("SELECT COUNT(*) FROM transactions WHERE referenceNo = :ref")
    suspend fun withReference(ref: String): Int

    /**
     * T24 (0.14.0): the SMS and email spends a backup import surely holds (same amount within the window
     * and the same card digits or bank reference), paired with an imported row, so they are marked rather than deleted.
     */
    @Query(
        "SELECT s.id AS smsId, MIN(f.id) AS importedId FROM transactions s JOIN transactions f ON f.origin = 'import' " +
            "AND f.amountPaise = s.amountPaise AND ABS(f.timeMillis - s.timeMillis) <= $DUPLICATE_WINDOW_MS " +
            "AND ((f.accountLast4 IS NOT NULL AND s.accountLast4 IS NOT NULL AND (f.accountLast4 = s.accountLast4 " +
            "OR f.accountLast4 LIKE '%' || s.accountLast4 OR s.accountLast4 LIKE '%' || f.accountLast4)) " +
            "OR (f.referenceNo IS NOT NULL AND f.referenceNo = s.referenceNo)) " +
            "WHERE s.origin IN ('sms', 'email') GROUP BY s.id",
    )
    suspend fun smsSurelyInImport(): List<SmsImportPair>

    /** SMS and email spends an earlier import marked "same spend", so a new import starts from a clean slate. */
    @Query(
        "SELECT id FROM transactions WHERE excluded = 1 AND origin IN ('sms', 'email') AND id IN " +
            "(SELECT secondId FROM duplicate_pairs WHERE origin = 'sms-import')",
    )
    suspend fun allSmsExcludedByImport(): List<Long>

    /**
     * SMS spends that may be in the new backup file but can't be told apart for sure: same
     * amount within the window, with the card digits missing on one side. These go to Review.
     */
    @Query(
        "SELECT s.id AS smsId, MIN(f.id) AS importedId FROM transactions s JOIN transactions f ON f.origin = 'import' " +
            "AND f.amountPaise = s.amountPaise AND ABS(f.timeMillis - s.timeMillis) <= $DUPLICATE_WINDOW_MS " +
            "WHERE s.origin IN ('sms', 'email') AND s.excluded = 0 AND (f.accountLast4 IS NULL OR s.accountLast4 IS NULL) " +
            "AND (f.referenceNo IS NULL OR s.referenceNo IS NULL OR f.referenceNo = s.referenceNo) GROUP BY s.id",
    )
    suspend fun smsMaybeInImport(): List<SmsImportPair>

    @Query("SELECT MAX(timeMillis) FROM transactions WHERE origin = 'import'")
    suspend fun latestImportedMillis(): Long?

    /** Each merchant's categories with how often they were used, most used first. */
    @Query(
        "SELECT merchant, TRIM(category) AS category, COUNT(*) AS uses FROM transactions WHERE excluded = 0 AND merchant IS NOT NULL " +
            "AND category IS NOT NULL AND TRIM(category) != '' AND kind IN (:spendKinds) GROUP BY merchant, TRIM(category) ORDER BY uses DESC",
    )
    suspend fun merchantCategories(spendKinds: List<String>): List<MerchantCategory>

    /** Spends an email could describe: same amount, near the time, not already matched to an email. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND amountPaise = :amountPaise AND kind IN (:kinds) " +
            "AND timeMillis BETWEEN :fromMillis AND :toMillis " +
            "AND id NOT IN (SELECT transactionId FROM email_seen WHERE transactionId IS NOT NULL)",
    )
    suspend fun emailCandidates(amountPaise: Long, kinds: List<String>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** Adds what an email says: the full shop name, and items or points to the note. */
    @Query(
        "UPDATE transactions SET merchant = COALESCE(:merchant, merchant), note = CASE WHEN :note IS NULL THEN note " +
            "WHEN note IS NULL OR TRIM(note) = '' THEN :note ELSE note || ' · ' || :note END WHERE id = :id",
    )
    suspend fun addEmailDetails(id: Long, merchant: String?, note: String?)

    /** Spends with a shop name since [fromMillis], for finding subscriptions. */
    @Query(
        "SELECT timeMillis, amountPaise, merchant FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) " +
            "AND merchant IS NOT NULL AND TRIM(merchant) != '' AND timeMillis >= :fromMillis",
    )
    suspend fun chargesSince(spendKinds: List<String>, fromMillis: Long): List<ChargeRow>

    /** Money in (salary, refunds, cashback) in a time span. Every category counts here. */
    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:kinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis",
    )
    fun moneyBetween(kinds: List<String>, fromMillis: Long, toMillis: Long): Flow<SpendTotal>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:kinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis",
    )
    suspend fun moneyBetweenNow(kinds: List<String>, fromMillis: Long, toMillis: Long): SpendTotal

    /**
     * Money in for a month with #110's rule: a salary up to [earlyMillis] before the month starts
     * counts in it, and one in the last [earlyMillis] of the month counts in the next. The same
     * rule as FinMonth.moneyInMonth. With earlyMillis 0 this is moneyBetween.
     */
    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:kinds) AND (" +
            "(timeMillis >= :fromMillis AND timeMillis < :toMillis AND NOT (:earlyMillis > 0 AND timeMillis >= :toMillis - :earlyMillis AND " + SALARY_SQL + ")) " +
            "OR (:earlyMillis > 0 AND timeMillis >= :fromMillis - :earlyMillis AND timeMillis < :fromMillis AND " + SALARY_SQL + "))",
    )
    fun moneyInBetween(kinds: List<String>, fromMillis: Long, toMillis: Long, earlyMillis: Long): Flow<SpendTotal>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:kinds) AND (" +
            "(timeMillis >= :fromMillis AND timeMillis < :toMillis AND NOT (:earlyMillis > 0 AND timeMillis >= :toMillis - :earlyMillis AND " + SALARY_SQL + ")) " +
            "OR (:earlyMillis > 0 AND timeMillis >= :fromMillis - :earlyMillis AND timeMillis < :fromMillis AND " + SALARY_SQL + "))",
    )
    suspend fun moneyInBetweenNow(kinds: List<String>, fromMillis: Long, toMillis: Long, earlyMillis: Long): SpendTotal

    /** The rows [moneyInBetween] counts, newest first, for the money-in screen. */
    @Query(
        "SELECT * FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:kinds) AND (" +
            "(timeMillis >= :fromMillis AND timeMillis < :toMillis AND NOT (:earlyMillis > 0 AND timeMillis >= :toMillis - :earlyMillis AND " + SALARY_SQL + ")) " +
            "OR (:earlyMillis > 0 AND timeMillis >= :fromMillis - :earlyMillis AND timeMillis < :fromMillis AND " + SALARY_SQL + "))" + " ORDER BY timeMillis DESC",
    )
    fun moneyInRowsShifted(kinds: List<String>, fromMillis: Long, toMillis: Long, earlyMillis: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis" + COUNTED_ONLY,
    )
    suspend fun spendBetweenNow(spendKinds: List<String>, fromMillis: Long, toMillis: Long): SpendTotal

    /** 1.3.0 (I4): entries of these kinds in a time span, for the import's repeat check. */
    @Query("SELECT * FROM transactions WHERE kind IN (:kinds) AND timeMillis BETWEEN :fromMillis AND :toMillis")
    suspend fun kindsBetween(kinds: List<String>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** 1.1.1 (T5): any entry; the repository keeps a copy for Undo and so it never comes back. */
    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteAny(id: Long): Int

    /** Only Don's own entries can be deleted; imported rows come back with the next import. */
    @Query("DELETE FROM transactions WHERE id = :id AND origin = 'manual'")
    suspend fun deleteManual(id: Long): Int

    /** Puts back the fields an email read changed (second audit Y4). */
    @Query("UPDATE transactions SET kind = :kind, merchant = :merchant, note = :note WHERE id = :id")
    suspend fun restoreFields(id: Long, kind: String, merchant: String?, note: String?)

    /** #120: credits moved out of money in as Don's own transfers, for the Money in screen's "left out" line. */
    @Query("SELECT * FROM transactions WHERE id IN (:ids) AND kind = 'TRANSFER' AND timeMillis >= :fromMillis AND timeMillis < :toMillis")
    suspend fun leftOutTransfers(ids: List<Long>, fromMillis: Long, toMillis: Long): List<TransactionEntity>

    /** #122: refunds, cashback and money in saved with a minus sign by an older backup. */
    @Query("UPDATE transactions SET amountPaise = -amountPaise WHERE amountPaise < 0 AND kind IN ('REFUND', 'CASHBACK', 'INCOME', 'WALLET_IN')")
    suspend fun fixMinusMoneyIn(): Int

    /** X6: removes spends that came only from the email file. Never touches SMS, backup or typed rows. */
    @Query("DELETE FROM transactions WHERE id IN (:ids) AND origin = 'email'")
    suspend fun deleteEmailRows(ids: List<Long>): Int
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    fun all(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY name COLLATE NOCASE")
    suspend fun allNow(): List<CategoryEntity>

    /** Adds categories that don't exist yet; existing ones keep Don's settings. */
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertNew(rows: List<CategoryEntity>)

    @Query("UPDATE categories SET counted = :counted WHERE name = :name")
    suspend fun setCounted(name: String, counted: Boolean)

    /** Makes sure every category a transaction uses is listed, so it can be switched off. */
    @Query(
        "INSERT OR IGNORE INTO categories (name, iconKey, counted) SELECT DISTINCT TRIM(category), NULL, 1 " +
            "FROM transactions WHERE category IS NOT NULL AND TRIM(category) != ''",
    )
    suspend fun fillFromTransactions()

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun byName(name: String): CategoryEntity?

    /** Don's icon and colour for a category (#79, #80). */
    @Query("UPDATE categories SET iconKey = :iconKey, colorIndex = :colorIndex WHERE name = :name")
    suspend fun setLook(name: String, iconKey: String?, colorIndex: Int?)

    @Query("DELETE FROM categories WHERE name = :name")
    suspend fun delete(name: String)

    /** Spends, budgets and shop rules that use [name]: a category can be deleted only when this is 0. */
    @Query(
        "SELECT (SELECT COUNT(*) FROM transactions WHERE TRIM(category) = :name) + " +
            "(SELECT COUNT(*) FROM budgets WHERE category = :name) + " +
            "(SELECT COUNT(*) FROM category_rules WHERE category = :name)",
    )
    suspend fun uses(name: String): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE TRIM(category) = :name")
    fun spendCount(name: String): Flow<Int>

    // ---- Renaming moves everything that uses the old name ----

    @Query("UPDATE transactions SET category = :to WHERE TRIM(category) = :from")
    suspend fun renameInTransactions(from: String, to: String): Int

    @Query("UPDATE transaction_edits SET category = :to WHERE category = :from")
    suspend fun renameInEdits(from: String, to: String)

    @Query("UPDATE category_rules SET category = :to WHERE category = :from")
    suspend fun renameInRules(from: String, to: String)

    /** When both names have a budget, the new name's budget stays and the old one goes. */
    @Query("DELETE FROM budgets WHERE category = :from AND EXISTS (SELECT 1 FROM budgets WHERE category = :to)")
    suspend fun dropBudgetIfTaken(from: String, to: String)

    @Query("UPDATE budgets SET category = :to WHERE category = :from")
    suspend fun renameInBudgets(from: String, to: String)

    @Query("DELETE FROM budget_alerts WHERE category = :from")
    suspend fun dropAlerts(from: String)

    @Query("SELECT * FROM category_renames")
    suspend fun renames(): List<CategoryRenameEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun putRename(row: CategoryRenameEntity)

    /** A chain A to B then B to C becomes A to C. */
    @Query("UPDATE category_renames SET toName = :to WHERE toName = :from")
    suspend fun followRename(from: String, to: String)

    /** Renaming back to an old name, or a name that once went elsewhere, ends that rename. */
    @Query("DELETE FROM category_renames WHERE fromName = :name OR fromName = toName")
    suspend fun clearRenamesFrom(name: String)
}

/** Questions the app asked and Don answered, card links and the newest balances from SMS (0.8.0). */
@Dao
interface ExtrasDao {
    @Query("SELECT * FROM question_answers")
    suspend fun answers(): List<QuestionAnswerEntity>

    @Query("SELECT * FROM question_answers")
    fun answersFlow(): Flow<List<QuestionAnswerEntity>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun answer(row: QuestionAnswerEntity)

    @Query("SELECT COUNT(*) FROM question_answers WHERE answeredAtMillis >= :sinceMillis")
    suspend fun answeredSince(sinceMillis: Long): Int

    @Query("SELECT * FROM card_links")
    fun cardLinks(): Flow<List<CardLinkEntity>>

    @Query("SELECT * FROM card_links")
    suspend fun cardLinksNow(): List<CardLinkEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun putCardLink(row: CardLinkEntity)

    @Query("SELECT * FROM account_balances")
    fun balances(): Flow<List<AccountBalanceEntity>>

    @Query("SELECT * FROM account_balances WHERE last4 = :last4")
    suspend fun balance(last4: String): AccountBalanceEntity?

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun putBalance(row: AccountBalanceEntity)
}

@Dao
interface TransactionEditDao {
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(row: TransactionEditEntity)

    @Query("SELECT * FROM transaction_edits")
    suspend fun all(): List<TransactionEditEntity>

    @Query("SELECT * FROM transaction_edits WHERE spendKey = :key OR editedKey = :key LIMIT 1")
    suspend fun find(key: String): TransactionEditEntity?

    @Query("DELETE FROM transaction_edits WHERE spendKey = :key")
    suspend fun delete(key: String)
}

/** One earlier spend, for suggestions (#106, #107). */
data class HistoryRow(
    val merchant: String?,
    val category: String?,
    val amountPaise: Long,
    val timeMillis: Long,
    val bank: String?,
    val accountLast4: String?,
)

/** One entry's shop and note, for the shop name clean-up. */
data class ShopField(val id: Long, val merchant: String?, val note: String?)

/** The duplicate window in milliseconds, for SQL. Same as DuplicateDetector.WINDOW_MILLIS. */
const val DUPLICATE_WINDOW_MS: Long = 600_000

/** An SMS spend and the imported row it may be, for Review. */
data class SmsImportPair(val smsId: Long, val importedId: Long)

@Dao
interface DuplicateDao {
    @Insert suspend fun insertAll(rows: List<DuplicatePairEntity>)

    @Query("DELETE FROM duplicate_pairs WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    /** 1.3.0: pairs that name any of these entries, when an import is undone. */
    @Query("DELETE FROM duplicate_pairs WHERE firstId IN (:ids) OR secondId IN (:ids)")
    suspend fun deleteFor(ids: List<Long>)

    @Query("SELECT secondId FROM duplicate_pairs WHERE origin = :origin AND decision = :decision")
    suspend fun secondIdsDecided(origin: String, decision: String): List<Long>

    @Query("SELECT * FROM duplicate_pairs WHERE id = :id")
    suspend fun get(id: Long): DuplicatePairEntity?

    @Query("UPDATE duplicate_pairs SET decision = :decision, decidedAtMillis = :atMillis WHERE id = :id")
    suspend fun setDecision(id: Long, decision: String, atMillis: Long?)

    /** Other "same spend" calls that also hide [secondId], so an undo doesn't bring it back early. */
    @Query("SELECT COUNT(*) FROM duplicate_pairs WHERE secondId = :secondId AND decision = 'SAME' AND id != :exceptId")
    suspend fun otherSameCalls(secondId: Long, exceptId: Long): Int

    @Query("SELECT COUNT(*) FROM duplicate_pairs WHERE decision = 'PENDING'")
    fun pendingCount(): Flow<Int>

    /** Sure matches (same reference number) first, then newest. */
    @Transaction
    @Query(
        "SELECT duplicate_pairs.* FROM duplicate_pairs JOIN transactions t ON t.id = duplicate_pairs.firstId " +
            "WHERE decision = 'PENDING' ORDER BY certain DESC, t.timeMillis DESC",
    )
    fun pending(): Flow<List<DuplicatePairWithSpends>>

    /** P6 (1.2.0): the pairs waiting now, for the AI's questions. */
    @Transaction
    @Query("SELECT * FROM duplicate_pairs WHERE decision = 'PENDING' ORDER BY certain DESC LIMIT :limit")
    suspend fun pendingNow(limit: Int): List<DuplicatePairWithSpends>

    @Transaction
    @Query("SELECT * FROM duplicate_pairs WHERE decision != 'PENDING' ORDER BY decidedAtMillis DESC LIMIT :limit")
    fun recentlyDecided(limit: Int): Flow<List<DuplicatePairWithSpends>>

    /** Every call Don has made, so a re-import can carry them over. */
    @Transaction
    @Query("SELECT * FROM duplicate_pairs WHERE decision != 'PENDING'")
    suspend fun allDecided(): List<DuplicatePairWithSpends>
}

@Dao
interface ReferenceDao {
    @Insert suspend fun insertRules(rows: List<CategoryRuleEntity>)
    @Insert suspend fun insertBills(rows: List<BillReminderEntity>)

    @Query("DELETE FROM category_rules WHERE origin = :origin") suspend fun deleteRules(origin: String)

    /** E4 (1.1.1): "Always use this category for this shop", one rule per shop, set by Don. */
    @Query("SELECT * FROM category_rules WHERE origin = 'shop' ORDER BY merchantKey")
    fun shopCategoryRules(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules WHERE origin = 'shop'")
    suspend fun shopCategoryRulesNow(): List<CategoryRuleEntity>

    @Query("DELETE FROM category_rules WHERE origin = 'shop' AND merchantKey = :key")
    suspend fun deleteShopCategoryRule(key: String)
    @Query("DELETE FROM bill_reminders WHERE origin = :origin") suspend fun deleteBills(origin: String)
}

@Dao
interface ImportDao {
    @Insert suspend fun insert(row: ImportEntity): Long

    @Query("SELECT * FROM imports ORDER BY importedAtMillis DESC LIMIT 1")
    fun latest(): Flow<ImportEntity?>
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY monthlyPaise DESC")
    fun all(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets")
    suspend fun allNow(): List<BudgetEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(rows: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE category = :category")
    suspend fun delete(category: String)

    @Query("SELECT * FROM monthly_budget ORDER BY fromMonth")
    fun monthlyChanges(): Flow<List<MonthlyBudgetEntity>>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertMonthly(row: MonthlyBudgetEntity)

    /** Returns -1 when this alert was already sent. */
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun recordAlert(row: BudgetAlertEntity): Long
}

@Dao
interface BillDao {
    @Query("SELECT * FROM bills ORDER BY active DESC, nextDueEpochDay")
    fun all(): Flow<List<BillEntity>>

    @Query("SELECT * FROM bills WHERE active = 1 ORDER BY nextDueEpochDay LIMIT 1")
    fun next(): Flow<BillEntity?>

    @Query("SELECT * FROM bills")
    suspend fun allNow(): List<BillEntity>

    @Query("SELECT * FROM bills WHERE id = :id")
    suspend fun get(id: Long): BillEntity?

    @Insert suspend fun insert(row: BillEntity): Long

    @androidx.room.Update suspend fun update(row: BillEntity)

    @Query("DELETE FROM bills WHERE id = :id")
    suspend fun delete(id: Long)

    /** Returns -1 when this reminder was already sent. */
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun recordAlert(row: BillAlertEntity): Long
}

@Dao
interface SmsDao {
    @Query("SELECT smsId FROM sms_seen WHERE smsId IN (:ids)")
    suspend fun seen(ids: List<Long>): List<Long>

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insert(rows: List<SmsSeenEntity>)

    @Query("SELECT MAX(receivedMillis) FROM sms_seen")
    suspend fun lastReceivedMillis(): Long?

    /** 1.1.1: the rows of these SMS, to read the ones that added or matched an entry again. */
    @Query("SELECT * FROM sms_seen WHERE smsId IN (:ids)")
    suspend fun rows(ids: List<Long>): List<SmsSeenEntity>

    /** E3: bank SMS skipped on purpose lately, newest first; their reason is in maskedText, never the text. */
    @Query("SELECT * FROM sms_seen WHERE outcome = 'IGNORED' AND maskedText IS NOT NULL ORDER BY receivedMillis DESC LIMIT 30")
    suspend fun skippedRecent(): List<SmsSeenEntity>

    @Query("SELECT * FROM sms_seen WHERE outcome = 'IGNORED' AND maskedText IS NOT NULL ORDER BY receivedMillis DESC LIMIT 30")
    fun skipped(): Flow<List<SmsSeenEntity>>

    /** 1.1.1 (R3): the SMS that added an entry, if one did. */
    @Query("SELECT smsId FROM sms_seen WHERE transactionId = :transactionId AND outcome = 'ADDED' LIMIT 1")
    suspend fun smsFor(transactionId: Long): Long?

    /** 1.1.1: sets what an SMS came to, when a fix or its undo changes it. */
    @Query("UPDATE sms_seen SET outcome = :outcome, transactionId = :transactionId, maskedText = :maskedText, dismissed = 0 WHERE smsId = :smsId")
    suspend fun setOutcome(smsId: Long, outcome: String, transactionId: Long?, maskedText: String?)

    @Query(
        "SELECT SUM(outcome = 'ADDED') AS added, SUM(outcome = 'DUPLICATE') AS duplicates, " +
            "SUM(outcome = 'NOT_UNDERSTOOD' AND dismissed = 0) AS notUnderstood, SUM(outcome = 'IGNORED') AS ignored, " +
            "MAX(receivedMillis) AS lastReadMillis FROM sms_seen",
    )
    fun counts(): Flow<SmsCounts?>

    @Query("SELECT * FROM sms_seen WHERE outcome = 'NOT_UNDERSTOOD' AND dismissed = 0 ORDER BY receivedMillis DESC LIMIT 100")
    fun notUnderstood(): Flow<List<SmsSeenEntity>>

    /** Forgets the text once Don has looked at it. */
    @Query("UPDATE sms_seen SET dismissed = 1, maskedText = NULL WHERE smsId = :smsId")
    suspend fun dismiss(smsId: Long)

    /** A message the user taught Aagaaru to read (A5): now added, its text no longer kept. */
    @Query("UPDATE sms_seen SET outcome = 'ADDED', transactionId = :transactionId, maskedText = NULL WHERE smsId = :smsId")
    suspend fun markTaught(smsId: Long, transactionId: Long)

    /** Each bank SMS read from [fromMillis] on: which bank and when, for the missing SMS check (G1). */
    @Query("SELECT bank, receivedMillis FROM sms_seen WHERE receivedMillis >= :fromMillis AND bank IS NOT NULL")
    suspend fun receivedSince(fromMillis: Long): List<SmsTime>

    /** A message taught as not money or as a bill (#127, #128): skipped from now on, its text forgotten. */
    @Query("UPDATE sms_seen SET outcome = 'IGNORED', maskedText = NULL WHERE smsId = :smsId")
    suspend fun markNotMoney(smsId: Long)

    @Query("SELECT MIN(receivedMillis) FROM sms_seen WHERE outcome = 'NOT_UNDERSTOOD' AND dismissed = 0")
    suspend fun earliestNotUnderstood(): Long?

    /** Lets these SMS be read again with newer rules. Ones Don dismissed stay dismissed. */
    @Query("DELETE FROM sms_seen WHERE outcome = 'NOT_UNDERSTOOD' AND dismissed = 0 AND smsId IN (:ids)")
    suspend fun forgetNotUnderstood(ids: List<Long>)

    /** Of [ids], the bank SMS read before and skipped as not money (reminders, offers, statements). */
    @Query("SELECT smsId FROM sms_seen WHERE outcome = 'IGNORED' AND smsId IN (:ids)")
    suspend fun skipped(ids: List<Long>): List<Long>

    /** Drops the old rows of SMS that a newer read found to be money, so the new rows take their place. */
    @Query("DELETE FROM sms_seen WHERE smsId IN (:ids)")
    suspend fun forget(ids: List<Long>)

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insertLeftovers(rows: List<SmsLeftoverEntity>)

    @Query("SELECT * FROM sms_leftovers WHERE receivedMillis >= :fromMillis ORDER BY receivedMillis DESC")
    suspend fun leftoversSince(fromMillis: Long): List<SmsLeftoverEntity>

    /** SMS rows whose transaction a backup import replaced are marked as duplicates. */
    @Query("UPDATE sms_seen SET outcome = 'DUPLICATE', transactionId = NULL WHERE outcome = 'ADDED' AND transactionId NOT IN (SELECT id FROM transactions)")
    suspend fun markReplaced()
}

@Dao
interface EmailDao {
    @Query("SELECT emailId FROM email_seen WHERE emailId IN (:ids)")
    suspend fun seen(ids: List<String>): List<String>

    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE)
    suspend fun insert(row: EmailSeenEntity)

    /** When the newest email read that changed anything ran (X6, Y4), or null. */
    @Query("SELECT MAX(readAtMillis) FROM email_seen WHERE outcome IN ('ADDED', 'PENDING', 'MATCHED')")
    suspend fun lastAddedAt(): Long?

    /** Everything one read changed, for Undo (second audit Y4). */
    @Query("SELECT * FROM email_seen WHERE readAtMillis = :at AND outcome IN ('ADDED', 'PENDING', 'MATCHED')")
    suspend fun changedAt(at: Long): List<EmailSeenEntity>

    /** Undone rows stay, so the same emails are not added again by the next read. */
    @Query("UPDATE email_seen SET outcome = 'UNDONE' WHERE outcome IN ('ADDED', 'PENDING', 'MATCHED') AND readAtMillis = :at")
    suspend fun markUndone(at: Long)

    /** Entries from the email file waiting for Don's Keep or Remove (second audit Y8). */
    @Query("SELECT * FROM email_seen WHERE outcome = 'PENDING' AND transactionId IS NOT NULL ORDER BY readAtMillis")
    suspend fun pending(): List<EmailSeenEntity>

    @Query("SELECT * FROM email_seen WHERE transactionId = :id AND outcome = 'PENDING' LIMIT 1")
    suspend fun pendingFor(id: Long): EmailSeenEntity?

    @Query("UPDATE email_seen SET outcome = :outcome WHERE emailId = :emailId")
    suspend fun setOutcome(emailId: String, outcome: String)
}

@Dao
interface RuleDao {
    @Query("SELECT * FROM class_rules")
    fun classRules(): Flow<List<ClassRuleEntity>>

    @Query("SELECT * FROM class_rules")
    suspend fun classRulesNow(): List<ClassRuleEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertClassRule(row: ClassRuleEntity)

    @Query("DELETE FROM class_rules WHERE merchantKey = :key")
    suspend fun deleteClassRule(key: String)

    @Query("UPDATE categories SET regularity = :regularity WHERE name = :name")
    suspend fun setCategoryRegularity(name: String, regularity: String?)

    @Query("SELECT * FROM payee_rules ORDER BY label COLLATE NOCASE")
    fun payeeRules(): Flow<List<PayeeRuleEntity>>

    @Query("SELECT * FROM payee_rules")
    suspend fun payeeRulesNow(): List<PayeeRuleEntity>

    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsertPayeeRule(row: PayeeRuleEntity)

    @Query("DELETE FROM payee_rules WHERE payeeKey = :key")
    suspend fun deletePayeeRule(key: String)
}

/** #110: a money-in row that is a salary, by its category or shop name. */
const val SALARY_SQL = "(LOWER(COALESCE(category, '')) LIKE '%salary%' OR LOWER(COALESCE(merchant, '')) LIKE '%salary%')"
