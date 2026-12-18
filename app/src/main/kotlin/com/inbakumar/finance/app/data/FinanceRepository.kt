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
            val duplicatePairs = DuplicateDetector().findPairs(parsed.transactions).size
            val r = parsed.report
            val summary = ImportEntity(
                importedAtMillis = nowMillis,
                records = r.records,
                transactions = parsed.transactions.size,
                categoryRules = parsed.categoryRules.size,
                billReminders = parsed.billReminders.size,
                categories = parsed.categories.size,
                skipped = r.skippedNoDate + r.skippedBadAmount,
                duplicatePairs = duplicatePairs,
            )
            val database = database()
            database.withTransaction {
                database.transactions().deleteByOrigin(ORIGIN_IMPORT)
                database.reference().deleteRules(ORIGIN_IMPORT)
                database.reference().deleteBills(ORIGIN_IMPORT)
                parsed.transactions.chunked(CHUNK).forEach { batch ->
                    database.transactions().insertAll(batch.map { it.toEntity(ORIGIN_IMPORT) })
                }
                parsed.categoryRules.chunked(CHUNK).forEach { batch ->
                    database.reference().insertRules(batch.map { it.toEntity(ORIGIN_IMPORT) })
                }
                database.reference().insertBills(parsed.billReminders.map { it.toEntity(ORIGIN_IMPORT) })
                database.reference().upsertCategories(parsed.categories.map { it.toEntity() })
                database.imports().insert(summary)
            }
            summary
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
