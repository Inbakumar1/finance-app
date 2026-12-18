package com.inbakumar.finance.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert suspend fun insertAll(rows: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE origin = :origin")
    suspend fun deleteByOrigin(origin: String)

    @Query("SELECT COUNT(*) FROM transactions")
    fun count(): Flow<Int>

    @Query(
        "SELECT COUNT(*) AS count, SUM(amountPaise) AS totalPaise FROM transactions " +
            "WHERE kind IN (:spendKinds) AND timeMillis >= :fromMillis AND timeMillis < :toMillis",
    )
    fun spendBetween(spendKinds: List<String>, fromMillis: Long, toMillis: Long): Flow<SpendTotal>

    @Query("SELECT * FROM transactions WHERE kind IN (:spendKinds) ORDER BY timeMillis DESC LIMIT :limit")
    fun recentSpends(spendKinds: List<String>, limit: Int): Flow<List<TransactionEntity>>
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
