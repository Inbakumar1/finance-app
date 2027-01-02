package com.inbakumar.finance.core.importer

import java.io.InputStream
import java.util.zip.ZipInputStream

/**
 * 1.3.0 (I1): reads the first sheet of an Excel (.xlsx) file as rows of text, on the phone, with no
 * library: an .xlsx is a zip of XML parts. Numbers come back as written ("1234.5"), dates as Excel day
 * numbers ("46024.5"), which [UpiStatement] turns into dates. Formulas show their last saved value.
 */
object Xlsx {
    /** More cells than any statement has; a file past it is not read further. */
    const val MAX_CELLS = 400_000
    private const val MAX_PART_BYTES = 40L * 1024 * 1024

    class NotExcel(message: String) : Exception(message)

    fun rows(input: InputStream): List<List<String>> {
        val parts = HashMap<String, String>()
        ZipInputStream(input).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                val name = e.name.trimStart('/')
                if (name == "xl/sharedStrings.xml" || name == "xl/workbook.xml" || name.startsWith("xl/worksheets/sheet")) {
                    val bytes = zip.readBoundedBytes(MAX_PART_BYTES)
                    parts[name] = String(bytes, Charsets.UTF_8)
                }
            }
        }
        val sheetName = parts.keys.filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
            .minByOrNull { it.removePrefix("xl/worksheets/sheet").removeSuffix(".xml").toIntOrNull() ?: Int.MAX_VALUE }
            ?: throw NotExcel("This isn't an Excel file Aagaaru can read.")
        val shared = parts["xl/sharedStrings.xml"]?.let(::sharedStrings).orEmpty()
        return sheet(parts.getValue(sheetName), shared)
    }

    private fun ZipInputStream.readBoundedBytes(max: Long): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw NotExcel("This Excel file is too large to read.")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private val siRe = Regex("""<si\b[^>]*>(.*?)</si>""", RegexOption.DOT_MATCHES_ALL)
    private val tRe = Regex("""<t\b[^>]*>(.*?)</t>""", RegexOption.DOT_MATCHES_ALL)
    private val selfClosingSi = Regex("""<si\b[^>]*/>""")

    internal fun sharedStrings(xml: String): List<String> {
        // An empty <si/> still takes a place in the list.
        val normal = selfClosingSi.replace(xml, "<si></si>")
        return siRe.findAll(normal).map { si -> tRe.findAll(si.groupValues[1]).joinToString("") { unescape(it.groupValues[1]) } }.toList()
    }

    private val rowRe = Regex("""<row\b[^>]*>(.*?)</row>""", RegexOption.DOT_MATCHES_ALL)
    private val cellRe = Regex("""<c\b([^>]*?)(?:/>|>(.*?)</c>)""", RegexOption.DOT_MATCHES_ALL)
    private val refRe = Regex("""\br="([A-Z]+)\d+"""")
    private val typeRe = Regex("""\bt="([a-zA-Z]+)"""")
    private val vRe = Regex("""<v>(.*?)</v>""", RegexOption.DOT_MATCHES_ALL)

    internal fun sheet(xml: String, shared: List<String>): List<List<String>> {
        val out = ArrayList<List<String>>()
        var cells = 0
        for (row in rowRe.findAll(xml)) {
            val line = ArrayList<String>()
            for (c in cellRe.findAll(row.groupValues[1])) {
                if (++cells > MAX_CELLS) return out
                val attrs = c.groupValues[1]
                val body = c.groupValues.getOrNull(2).orEmpty()
                val col = refRe.find(attrs)?.groupValues?.get(1)?.let(::columnIndex) ?: line.size
                val type = typeRe.find(attrs)?.groupValues?.get(1)
                val raw = vRe.find(body)?.groupValues?.get(1)
                val value = when (type) {
                    "s" -> raw?.trim()?.toIntOrNull()?.let { shared.getOrNull(it) }.orEmpty()
                    "inlineStr" -> tRe.findAll(body).joinToString("") { unescape(it.groupValues[1]) }
                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                    else -> raw?.let(::unescape).orEmpty()
                }
                while (line.size < col) line += ""
                if (line.size == col) line += value else line[col] = value
            }
            out += line
        }
        return out
    }

    /** "A" is 0, "Z" 25, "AA" 26. */
    internal fun columnIndex(letters: String): Int = letters.fold(0) { acc, ch -> acc * 26 + (ch - 'A' + 1) } - 1

    private val numericEntity = Regex("""&#(x?[0-9a-fA-F]+);""")

    internal fun unescape(s: String): String = numericEntity.replace(
        s.replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&apos;", "'"),
    ) { m ->
        val v = m.groupValues[1]
        val code = if (v.startsWith("x")) v.drop(1).toIntOrNull(16) else v.toIntOrNull()
        code?.let { String(Character.toChars(it)) } ?: m.value
    }.replace("&amp;", "&")
}
