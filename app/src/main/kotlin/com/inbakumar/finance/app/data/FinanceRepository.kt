package com.inbakumar.finance.app.data

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.importer.BackupCsvImporter
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The one place that reads and writes money data. Everything stays on the phone:
 * the app has no internet permission.
 */
class FinanceRepository(
    private val context: Context,
    val zone: ZoneId = ZoneId.of("Asia/Kolkata"),
) {
    private val openLock = Mutex()
    @Volatile private var db: FinanceDatabase? = null

    suspend fun database(): FinanceDatabase = db ?: openLock.withLock {
        db ?: withContext(Dispatchers.IO) { FinanceDatabase.open(context) }.also { db = it }
    }

    /**
     * Reads a backup file the user picked and replaces any earlier backup import with it,
     * in one database transaction (all or nothing). The picked file itself is not copied.
     */
    suspend fun importBackupCsv(uri: Uri, nowMillis: Long = System.currentTimeMillis()): ImportEntity =
        withContext(Dispatchers.IO) {
            val parsed = context.contentResolver.openInputStream(uri)?.use { stream ->
                BackupCsvImporter(zone).import(utf8Reader(stream))
            } ?: error("The file could not be opened.")
            val pairs = DuplicateDetector().findPairs(parsed.transactions)
            val r = parsed.report
            val summary = ImportEntity(
                importedAtMillis = nowMillis,
                records = r.records,
                transactions = parsed.transactions.size,
                categoryRules = parsed.categoryRules.size,
                billReminders = parsed.billReminders.size,
                categories = parsed.categories.size,
                skipped = r.skippedNoDate + r.skippedBadAmount,
                duplicatePairs = pairs.size,
            )
            val database = database()
            database.withTransaction {
                database.duplicates().deleteByOrigin(ORIGIN_IMPORT)
                database.transactions().deleteByOrigin(ORIGIN_IMPORT)
                database.reference().deleteRules(ORIGIN_IMPORT)
                database.reference().deleteBills(ORIGIN_IMPORT)
                val idsBySourceRow = HashMap<Int, Long>(parsed.transactions.size * 2)
                parsed.transactions.chunked(CHUNK).forEach { batch ->
                    val ids = database.transactions().insertAll(batch.map { it.toEntity(ORIGIN_IMPORT) })
                    batch.forEachIndexed { i, t -> idsBySourceRow[t.sourceRow] = ids[i] }
                }
                database.duplicates().insertAll(linkDuplicatePairs(pairs, idsBySourceRow, ORIGIN_IMPORT))
                parsed.categoryRules.chunked(CHUNK).forEach { batch ->
                    database.reference().insertRules(batch.map { it.toEntity(ORIGIN_IMPORT) })
                }
                database.reference().insertBills(parsed.billReminders.map { it.toEntity(ORIGIN_IMPORT) })
                database.reference().upsertCategories(parsed.categories.map { it.toEntity() })
                database.imports().insert(summary)
            }
            summary
        }

    /**
     * Records Don's call on one pair. "Same spend" hides the later row from totals; "different"
     * keeps both. Nothing is deleted, so [undoDuplicate] can put it back.
     */
    suspend fun decideDuplicate(pairId: Long, sameSpend: Boolean, nowMillis: Long = System.currentTimeMillis()) {
        val database = database()
        database.withTransaction {
            val pair = database.duplicates().get(pairId) ?: return@withTransaction
            database.duplicates().setDecision(pairId, if (sameSpend) DECISION_SAME else DECISION_DIFFERENT, nowMillis)
            database.transactions().setExcluded(pair.secondId, sameSpend)
        }
    }

    suspend fun undoDuplicate(pairId: Long) {
        val database = database()
        database.withTransaction {
            val pair = database.duplicates().get(pairId) ?: return@withTransaction
            database.duplicates().setDecision(pairId, DECISION_PENDING, null)
            if (database.duplicates().otherSameCalls(pair.secondId, pairId) == 0) {
                database.transactions().setExcluded(pair.secondId, false)
            }
        }
    }

    private companion object {
        const val CHUNK = 1_000

        /** UTF-8 reader that drops a leading byte-order mark, which some exports add. */
        fun utf8Reader(stream: InputStream): BufferedReader {
            val reader = BufferedReader(InputStreamReader(stream, Charsets.UTF_8))
            reader.mark(1)
            if (reader.read() != 0xFEFF) reader.reset()
            return reader
        }
    }
}
