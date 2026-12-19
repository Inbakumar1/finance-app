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

    private fun find(context: Context, tree: Uri, fileName: String): Uri? {
        val parentId = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)
        context.contentResolver.query(
            children,
            arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getString(1) == fileName) return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
            }
        }
        return null
    }

    /** Replaces [fileName] in the folder with [text], creating it the first time. */
    fun write(context: Context, tree: Uri, fileName: String, text: String) {
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val target = find(context, tree, fileName)
            ?: DocumentsContract.createDocument(context.contentResolver, parent, "application/json", fileName)
            ?: error("The shared folder would not take a new file.")
        context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
            ?: error("The shared file could not be opened.")
    }

    /** The text of [fileName] in the folder, or null when there is no such file. Files over 2 MB are skipped. */
    fun read(context: Context, tree: Uri, fileName: String): String? {
        val target = find(context, tree, fileName) ?: return null
        return context.contentResolver.openInputStream(target)?.use { stream ->
            val bytes = stream.readNBytesCompat(2 * 1024 * 1024 + 1)
            if (bytes.size > 2 * 1024 * 1024) null else String(bytes, Charsets.UTF_8)
        }
    }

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
