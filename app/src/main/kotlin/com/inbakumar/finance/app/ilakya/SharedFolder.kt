package com.inbakumar.finance.app.ilakya

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

/**
 * Reads and writes one named file in the folder Don picked through Android's folder picker
 * (for example a Google Drive folder). Aagaaru has no internet permission: Drive's own app
 * uploads what is written here.
 */
object SharedFolder {
    /** The folder's name as the picker shows it, or null when it can't be read. */
    fun name(context: Context, tree: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    /** One file in the shared folder: where it is, when it last changed (0 if unknown) and its size (-1 if unknown). */
    data class Found(val uri: Uri, val modifiedMillis: Long, val size: Long)

    /**
     * The newest file named [fileName] in the folder. Drive makes a new file each day and bins the
     * old one, so for a moment two can show with the same name (N18); the newest wins.
     */
    fun find(context: Context, tree: Uri, fileName: String): Found? {
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        // D4 (1.1.1): Drive's app can answer from an old list, missing today's file. Ask it to look again
        // first, and when it says it is still loading, wait a moment (at most about 4 seconds) and ask again.
        runCatching { context.contentResolver.refresh(children, null, null) }
        repeat(4) {
            val loading = runCatching {
                context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
                    ?.use { it.extras?.getBoolean(DocumentsContract.EXTRA_LOADING, false) == true } == true
            }.getOrDefault(false)
            if (!loading) return@repeat
            Thread.sleep(1_000)
        }
        var best: Found? = null
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) != fileName) continue
                val found = Found(
                    DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                    if (c.isNull(2)) 0 else c.getLong(2),
                    if (c.isNull(3)) -1 else c.getLong(3),
                )
                if (best == null || found.modifiedMillis > best!!.modifiedMillis) best = found
            }
        }
        return best
    }

    /** 1.3.0 (I2): every file in the folder whose name [wanted] accepts, with its name. */
    fun list(context: Context, tree: Uri, wanted: (String) -> Boolean): List<Pair<String, Found>> {
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        runCatching { context.contentResolver.refresh(children, null, null) }
        val out = ArrayList<Pair<String, Found>>()
        context.contentResolver.query(
            children,
            arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                DocumentsContract.Document.COLUMN_SIZE,
            ),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                if (!wanted(name)) continue
                out += name to Found(
                    DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)),
                    if (c.isNull(2)) 0 else c.getLong(2),
                    if (c.isNull(3)) -1 else c.getLong(3),
                )
            }
        }
        return out
    }

    /** Replaces [fileName] in the folder with [text], creating it the first time. */
    fun write(context: Context, tree: Uri, fileName: String, text: String) {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val target = find(context, tree, fileName)?.uri
            ?: DocumentsContract.createDocument(context.contentResolver, parent, "application/json", fileName)
            ?: error("The shared folder would not take a new file.")
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("The shared file could not be opened.")
    }

    /** The text of [fileName] in the folder, or null when there is no such file. Files over 2 MB are skipped. */
    fun read(context: Context, tree: Uri, fileName: String): String? = readFound(context, tree, fileName)?.second

    /** The newest [fileName] with its text, or null when there is none or it is over 2 MB. */
    fun readFound(context: Context, tree: Uri, fileName: String): Pair<Found, String>? {
        val found = find(context, tree, fileName) ?: return null
        if (found.size > MAX_BYTES) return null
        return context.contentResolver.openInputStream(found.uri)?.use { stream ->
            val bytes = stream.readNBytesCompat(MAX_BYTES + 1)
            if (bytes.size > MAX_BYTES) null else found to String(bytes, Charsets.UTF_8)
        }
    }

    private const val MAX_BYTES = 2 * 1024 * 1024

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
