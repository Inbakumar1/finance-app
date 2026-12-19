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

@Dao
interface TransactionDao {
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

    /** Finds rows by merchant, category, note or bank, newest first. */
    @Query(
        "SELECT * FROM transactions WHERE excluded = 0 AND kind != 'BILL' AND (" +
            "merchant LIKE '%' || :text || '%' OR category LIKE '%' || :text || '%' OR " +
            "note LIKE '%' || :text || '%' OR bank LIKE '%' || :text || '%') " +
            "ORDER BY timeMillis DESC LIMIT :limit",
    )
    fun search(text: String, limit: Int): Flow<List<TransactionEntity>>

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

    @Insert suspend fun insert(row: TransactionEntity): Long

    /** Only Don's own entries can be deleted; imported rows come back with the next import. */
    @Query("DELETE FROM transactions WHERE id = :id AND origin = 'manual'")
    suspend fun deleteManual(id: Long): Int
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
}

@Dao
interface TransactionEditDao {
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE)
    suspend fun upsert(row: TransactionEditEntity)

    @Query("SELECT * FROM transaction_edits")
    suspend fun all(): List<TransactionEditEntity>
}

@Dao
interface DuplicateDao {
    @Insert suspend fun insertAll(rows: List<DuplicatePairEntity>)

    @Query("DELETE FROM duplicate_pairs WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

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
