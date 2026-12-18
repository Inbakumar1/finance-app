package com.inbakumar.finance.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert suspend fun insertAll(rows: List<TransactionEntity>): List<Long>

    @Query("DELETE FROM transactions WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    @Query("SELECT COUNT(*) FROM transactions WHERE excluded = 0")
    fun count(): Flow<Int>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE excluded = 0 AND kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis",
    )
    fun spendBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<SpendTotal>

    @Query("SELECT * FROM transactions WHERE excluded = 0 AND kind IN (:spendKinds) ORDER BY timeMillis DESC LIMIT :limit")
    fun recentSpends(spendKinds: List<String>, limit: Int): Flow<List<TransactionEntity>>

    @Query("UPDATE transactions SET excluded = :excluded WHERE id = :id")
    suspend fun setExcluded(id: Long, excluded: Boolean)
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
}

@Dao
interface ReferenceDao {
    @Insert suspend fun insertRules(rows: List<CategoryRuleEntity>)
    @Insert suspend fun insertBills(rows: List<BillReminderEntity>)
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) suspend fun upsertCategories(rows: List<CategoryEntity>)

    @Query("DELETE FROM category_rules WHERE origin = :origin") suspend fun deleteRules(origin: String)
    @Query("DELETE FROM bill_reminders WHERE origin = :origin") suspend fun deleteBills(origin: String)
}

@Dao
interface ImportDao {
    @Insert suspend fun insert(row: ImportEntity): Long

    @Query("SELECT * FROM imports ORDER BY importedAtMillis DESC LIMIT 1")
    fun latest(): Flow<ImportEntity?>
}
