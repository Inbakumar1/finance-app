package com.inbakumar.finance.core.importer

import java.io.Reader

/**
 * Streams records from the backup file's export: ';' separated, fields in double quotes,
 * "" for a literal quote, and line breaks allowed inside quoted fields.
 */
class SemicolonCsvReader(private val reader: Reader, private val delimiter: Char = ';') : Iterator<List<String>> {
    private var nextRecord: List<String>? = null
    private var done = false

    override fun hasNext(): Boolean {
        if (nextRecord == null && !done) nextRecord = readRecord()
        return nextRecord != null
    }

    override fun next(): List<String> {
        if (!hasNext()) throw NoSuchElementException()
        return nextRecord!!.also { nextRecord = null }
    }

    private fun readRecord(): List<String>? {
        val fields = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var sawAnything = false
        while (true) {
            val c = reader.read()
            if (c == -1) {
                done = true
                if (!sawAnything) return null
                fields.add(field.toString())
                return fields
            }
            sawAnything = true
            val ch = c.toChar()
            if (inQuotes) {
                if (ch == '"') {
                    reader.mark(1)
                    val peek = reader.read()
                    if (peek == '"'.code) field.append('"') else {
                        inQuotes = false
                        if (peek != -1) reader.reset() else done = true
                    }
                } else field.append(ch)
            } else when (ch) {
                '"' -> inQuotes = true
                delimiter -> { fields.add(field.toString()); field.setLength(0) }
                '\r' -> Unit
                '\n' -> { fields.add(field.toString()); return fields }
                else -> field.append(ch)
            }
        }
    }
}
