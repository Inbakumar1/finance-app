package com.inbakumar.finance.core.input

/** #tags in a transaction's note. */
object Tags {
    private val tagRe = Regex("""#([\p{L}\p{N}_]{1,30})""")

    /** The tags in [note], lowercase, in order, without repeats. */
    fun inNote(note: String?): List<String> =
        tagRe.findAll(note.orEmpty()).map { it.groupValues[1].lowercase() }.distinct().toList()

    /** The word being typed when the note ends in "#" or "#par", or null. */
    fun typing(note: String): String? = Regex("""#([\p{L}\p{N}_]*)$""").find(note)?.groupValues?.get(1)?.lowercase()

    /**
     * Tags from past notes that start with [prefix], most used first, at most [limit].
     * Tags already in the current note are left out.
     */
    fun suggest(pastNotes: List<String?>, prefix: String, current: String = "", limit: Int = 6): List<String> {
        val used = inNote(current).toSet()
        return pastNotes.flatMap { inNote(it) }
            .groupingBy { it }.eachCount()
            .filterKeys { it.startsWith(prefix.lowercase()) && it !in used }
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(limit).map { it.key }
    }

    /** [note] with the half-typed tag at its end replaced by [tag] and a space. */
    fun complete(note: String, tag: String): String = note.replace(Regex("""#[\p{L}\p{N}_]*$"""), "#$tag ")
}
