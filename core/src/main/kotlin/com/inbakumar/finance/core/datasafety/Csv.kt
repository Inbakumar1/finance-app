package com.inbakumar.finance.core.datasafety

/** Plain CSV for Excel: commas, quotes doubled, a field quoted when it needs it, CRLF line ends. */
object Csv {
    fun field(value: String?): String {
        val v = value.orEmpty()
        // A leading = + - @ (or a tab or carriage return, OWASP's list; outside audit X4) would make
        // Excel run the text as a formula; a quote mark keeps it text. Plain numbers like -250 stay numbers.
        val safe = if (v.isNotEmpty() && v[0] in "=+-@\t\r\n" && v.toDoubleOrNull() == null) "'$v" else v
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun line(values: List<String?>): String = values.joinToString(",") { field(it) }

    fun write(header: List<String>, rows: Sequence<List<String?>>, out: Appendable) {
        out.append('\uFEFF') // so Excel reads ₹ and Tamil letters as UTF-8
        out.append(line(header)).append("\r\n")
        rows.forEach { out.append(line(it)).append("\r\n") }
    }
}
