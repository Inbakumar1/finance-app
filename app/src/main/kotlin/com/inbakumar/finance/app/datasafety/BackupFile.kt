package com.inbakumar.finance.app.datasafety

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import com.inbakumar.finance.app.data.DatabaseKey
import com.inbakumar.finance.app.data.FinanceDatabase
import com.inbakumar.finance.core.datasafety.BackupCrypto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Don's backup: every table of the encrypted database written out as JSON, then locked with his
 * own password (BackupCrypto), so a new phone can open it. Restore puts every table back.
 */
object BackupFile {
    const val FORMAT = 1
    private const val PASSWORD_FILE = "backup_pw_v1.bin"
    private val skipTables = setOf("android_metadata", "room_master_table", "sqlite_sequence")
    private val json = Json { ignoreUnknownKeys = true }

    /** Summary of what a backup holds, for the screen. */
    data class Summary(val createdAtMillis: Long, val transactions: Int, val dbVersion: Int)

    /** All tables as JSON bytes (not yet locked). */
    suspend fun dump(
        db: FinanceDatabase,
        nowMillis: Long = System.currentTimeMillis(),
        files: Map<String, String> = emptyMap(),
    ): ByteArray = db.withTransaction {
        val sql = db.openHelper.writableDatabase
        val tables = sql.query("SELECT name FROM sqlite_master WHERE type = 'table' ORDER BY name").use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0)) }
        }.filter { it !in skipTables }
        val root = buildJsonObject {
            put("app", "Aagaaru")
            put("format", FORMAT)
            put("dbVersion", sql.version)
            put("createdAtMillis", nowMillis)
            put("tables", buildJsonObject {
                tables.forEach { t ->
                    sql.query("SELECT * FROM `$t`").use { c -> put(t, tableJson(c)) }
                }
            })
            // 0.17.0: the small files kept beside the database (net worth, cards, accounts, shop names
            // and pictures, taught SMS), so a restore brings them back too. Older backups have none.
            if (files.isNotEmpty()) put("files", buildJsonObject { files.forEach { (name, text) -> put(name, text) } })
        }
        root.toString().toByteArray(Charsets.UTF_8)
    }

    private fun tableJson(c: Cursor): JsonObject = buildJsonObject {
        put("columns", buildJsonArray { c.columnNames.forEach { add(JsonPrimitive(it)) } })
        put("rows", buildJsonArray {
            while (c.moveToNext()) {
                add(buildJsonArray {
                    for (i in 0 until c.columnCount) {
                        add(
                            when (c.getType(i)) {
                                Cursor.FIELD_TYPE_NULL -> JsonNull
                                Cursor.FIELD_TYPE_INTEGER -> JsonPrimitive(c.getLong(i))
                                Cursor.FIELD_TYPE_FLOAT -> JsonPrimitive(c.getDouble(i))
                                Cursor.FIELD_TYPE_BLOB -> JsonPrimitive("blob:" + android.util.Base64.encodeToString(c.getBlob(i), android.util.Base64.NO_WRAP))
                                else -> JsonPrimitive(c.getString(i))
                            },
                        )
                    }
                })
            }
        })
    }

    fun summary(bytes: ByteArray): Summary {
        val root = json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        require(root["app"]?.jsonPrimitive?.contentOrNull == "Aagaaru") { "This file isn't an Aagaaru backup." }
        val txns = root["tables"]?.jsonObject?.get("transactions")?.jsonObject?.get("rows")?.jsonArray?.size ?: 0
        return Summary(root["createdAtMillis"]?.jsonPrimitive?.longOrNull ?: 0, txns, root["dbVersion"]?.jsonPrimitive?.int ?: 0)
    }

    /** The small files a 0.17.0 or later backup carries beside the tables: name to text. */
    fun files(bytes: ByteArray): Map<String, String> {
        val root = json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        return root["files"]?.jsonObject?.mapNotNull { (k, v) -> v.jsonPrimitive.contentOrNull?.let { k to it } }?.toMap() ?: emptyMap()
    }

    /**
     * Replaces everything in [db] with the backup, in one transaction: if anything fails, nothing
     * changes. A backup from a newer app version is refused. Tables or columns this version
     * doesn't have are skipped; returns how many transactions came back.
     */

    suspend fun restore(db: FinanceDatabase, bytes: ByteArray): Int {
        val root = json.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
        require(root["app"]?.jsonPrimitive?.contentOrNull == "Aagaaru") { "This file isn't an Aagaaru backup." }
        val sql = db.openHelper.writableDatabase
        val fileVersion = root["dbVersion"]?.jsonPrimitive?.int ?: 0
        require(fileVersion <= sql.version) { "This backup was made by a newer Aagaaru. Update the app first." }
        val tables = root["tables"]?.jsonObject ?: error("The backup has no tables.")
        var restored = 0
        db.withTransaction {
            val present = sql.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0)) }
            }
            // Clear every table first, children before parents does not matter: no foreign keys.
            present.filter { it !in skipTables }.forEach { sql.execSQL("DELETE FROM `$it`") }
            tables.forEach { (table, value) ->
                if (table !in present || table in skipTables) return@forEach
                val have = sql.query("PRAGMA table_info(`$table`)").use { c ->
                    buildSet { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
                }
                val cols = value.jsonObject["columns"]!!.jsonArray.map { it.jsonPrimitive.content }
                val keep = cols.indices.filter { cols[it] in have }
                if (keep.isEmpty()) return@forEach
                val insert = "INSERT INTO `$table` (" + keep.joinToString(",") { "`${cols[it]}`" } + ") VALUES (" +
                    keep.joinToString(",") { "?" } + ")"
                val rows = value.jsonObject["rows"]!!.jsonArray
                rows.forEach { row ->
                    val cells = row.jsonArray
                    sql.execSQL(insert, keep.map { cell(cells[it]) }.toTypedArray())
                }
                if (table == "transactions") restored = rows.size
            }
            // A backup from an older version may use older names for where rows came from.
            com.inbakumar.finance.app.data.ORIGIN_RENAME_SQL.forEach(sql::execSQL)
        }
        db.invalidationTracker.refreshVersionsAsync()
        return restored
    }

    private fun cell(v: kotlinx.serialization.json.JsonElement): Any? {
        if (v is JsonNull) return null
        val p = v.jsonPrimitive
        if (p.isString) {
            val s = p.content
            return if (s.startsWith("blob:")) android.util.Base64.decode(s.removePrefix("blob:"), android.util.Base64.NO_WRAP) else s
        }
        return p.longOrNull ?: p.doubleOrNull ?: p.content
    }

    /** "Aagaaru-backup-2026-12-19.aagaaru" */
    fun fileName(nowMillis: Long, zone: ZoneId): String =
        "Aagaaru-backup-" + DateTimeFormatter.ISO_LOCAL_DATE.format(Instant.ofEpochMilli(nowMillis).atZone(zone)) + ".aagaaru"

    // ---- The password kept for the weekly backup, sealed by the phone's Keystore ----

    fun savePassword(context: Context, password: CharArray) {
        val bytes = String(password).toByteArray(Charsets.UTF_8)
        File(context.noBackupFilesDir, PASSWORD_FILE).writeBytes(DatabaseKey.seal(bytes))
        bytes.fill(0)
    }

    fun password(context: Context): CharArray? {
        val f = File(context.noBackupFilesDir, PASSWORD_FILE)
        if (!f.exists()) return null
        return DatabaseKey.open(f.readBytes())?.let { String(it, Charsets.UTF_8).toCharArray() }
    }

    fun forgetPassword(context: Context) { File(context.noBackupFilesDir, PASSWORD_FILE).delete() }

    /** Locks [plain] with the saved password. */
    fun lock(context: Context, plain: ByteArray): ByteArray {
        val pw = password(context) ?: error("Set a backup password first.")
        return try {
            val locked = BackupCrypto.encrypt(plain, pw)
            // X3: a backup that can't be opened with the password isn't a backup; check before saving.
            check(BackupCrypto.decrypt(locked, pw).contentEquals(plain)) { "The backup didn't open again after locking." }
            locked
        } finally { pw.fill(' ') }
    }

    /**
     * Writes [bytes] as [name] in the folder Don picked, and keeps only the newest [keep] backups
     * there. The new backup is written and read back before the old one with today's name is
     * removed (outside audit X3), so a failed write never leaves him without a backup.
     */
    fun writeToFolder(context: Context, tree: Uri, name: String, bytes: ByteArray, keep: Int = 5): Uri {
        val folder = SafFolder(context, tree)
        val id = com.inbakumar.finance.core.datasafety.SafeReplace.write(folder, name, bytes, keep)
        return DocumentsContract.buildDocumentUriUsingTree(tree, id)
    }

    /** The picked folder through Android's document access. */
    private class SafFolder(context: Context, private val tree: Uri) : com.inbakumar.finance.core.datasafety.BackupFolder {
        private val resolver = context.contentResolver
        private val treeId = DocumentsContract.getTreeDocumentId(tree)
        private fun uri(id: String) = DocumentsContract.buildDocumentUriUsingTree(tree, id)

        override fun list(): List<com.inbakumar.finance.core.datasafety.BackupFolder.Doc> {
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, treeId)
            val out = ArrayList<com.inbakumar.finance.core.datasafety.BackupFolder.Doc>()
            resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                while (c.moveToNext()) out += com.inbakumar.finance.core.datasafety.BackupFolder.Doc(c.getString(0), c.getString(1) ?: "")
            }
            return out
        }

        override fun create(name: String): String {
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            val created = DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)
                ?: error("Could not create the backup file in that folder.")
            return DocumentsContract.getDocumentId(created)
        }

        override fun write(id: String, bytes: ByteArray) {
            resolver.openOutputStream(uri(id), "w")?.use { it.write(bytes) } ?: error("Could not write the backup file.")
        }

        override fun read(id: String): ByteArray =
            resolver.openInputStream(uri(id))?.use { it.readBytes() } ?: error("Could not read the backup file back.")

        override fun delete(id: String) {
            DocumentsContract.deleteDocument(resolver, uri(id))
        }
    }
}
