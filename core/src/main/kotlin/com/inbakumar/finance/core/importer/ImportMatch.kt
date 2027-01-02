package com.inbakumar.finance.core.importer

import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 1.3.0 (I4): sorts payments read from a statement or screenshot against what Aagaaru already has.
 * A sure repeat is not added, a maybe goes to Don as a question, a new one is added. Each saved entry
 * answers for one payment only, so two real ₹50 payments on one day are both kept.
 */
object ImportMatch {
    /** A saved entry, as the check needs it. */
    data class Saved(
        val id: Long, val atMillis: Long, val amountPaise: Long, val moneyIn: Boolean,
        val ref: String?, val last4: String?, val name: String?,
    )

    enum class Verdict { SURE, MAYBE, NEW }

    data class Result(val found: Found, val verdict: Verdict, val savedId: Long?, val why: String)

    private const val SURE_MINUTES = 10L
    private const val DAY_MS = 86_400_000L

    fun sort(found: List<Found>, saved: List<Saved>, zone: ZoneId): List<Result> {
        val used = HashSet<Long>()
        val results = arrayOfNulls<Result>(found.size)
        fun millis(f: Found): Long = LocalDateTime.of(f.date, f.time ?: java.time.LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        fun fits(f: Found, s: Saved) = s.id !in used && s.amountPaise == f.amountPaise && s.moneyIn == f.moneyIn &&
            !refsDiffer(f.ref, s.ref) && lastDigitsFit(f.last4, s.last4)

        // 1. The same UPI reference is the same payment.
        found.forEachIndexed { i, f ->
            val r = f.ref?.let(::refKey) ?: return@forEachIndexed
            saved.firstOrNull { it.id !in used && it.ref?.let(::refKey) == r && it.amountPaise == f.amountPaise }?.let { s ->
                used += s.id; results[i] = Result(f, Verdict.SURE, s.id, "same UPI reference")
            }
        }
        // 2. An exact time: the same amount within 10 minutes.
        found.forEachIndexed { i, f ->
            if (results[i] != null || !f.exact) return@forEachIndexed
            val at = millis(f)
            val near = saved.filter { fits(f, it) && kotlin.math.abs(it.atMillis - at) <= SURE_MINUTES * 60_000 }
                .minByOrNull { kotlin.math.abs(it.atMillis - at) } ?: return@forEachIndexed
            used += near.id
            results[i] = if (namesMatch(f.name, near.name) || near.name.isNullOrBlank() || f.name.isNullOrBlank()) {
                Result(f, Verdict.SURE, near.id, "same amount within $SURE_MINUTES minutes")
            } else Result(f, Verdict.MAYBE, near.id, "same amount within $SURE_MINUTES minutes, different name")
        }
        // 3. Only the day, or a near time: the same amount that day (a day either side for a near time).
        found.forEachIndexed { i, f ->
            if (results[i] != null) return@forEachIndexed
            val at = millis(f)
            val window = if (f.exact) DAY_MS else if (f.time == null && !f.timeGuessed) DAY_MS * 3 / 2 else DAY_MS
            val near = saved.filter { fits(f, it) && kotlin.math.abs(it.atMillis - at) <= window }
            val best = near.firstOrNull { namesMatch(f.name, it.name) } ?: near.minByOrNull { kotlin.math.abs(it.atMillis - at) }
            results[i] = if (best == null) Result(f, Verdict.NEW, null, "not in Aagaaru") else {
                used += best.id
                val sameDay = java.time.Instant.ofEpochMilli(best.atMillis).atZone(zone).toLocalDate() == f.date
                if (!f.exact && sameDay && namesMatch(f.name, best.name) && near.size == 1) Result(f, Verdict.SURE, best.id, "same amount and shop that day")
                else Result(f, Verdict.MAYBE, best.id, "same amount that day")
            }
        }
        return results.map { it!! }
    }

    /** References compare by their last 12 letters and digits, so a bank that adds a prefix still matches. */
    fun refKey(ref: String): String = ref.filter { it.isLetterOrDigit() }.uppercase().takeLast(12)

    private fun refsDiffer(a: String?, b: String?): Boolean =
        a != null && b != null && refKey(a).length >= 6 && refKey(b).length >= 6 && refKey(a) != refKey(b)

    private fun lastDigitsFit(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return true
        val x = a.filter(Char::isDigit)
        val y = b.filter(Char::isDigit)
        if (x.length < 2 || y.length < 2) return true
        return x.endsWith(y) || y.endsWith(x)
    }

    private val common = setOf(
        "pvt", "ltd", "private", "limited", "the", "and", "india", "store", "stores", "shop", "payment", "payments", "upi",
        "marketing", "services", "service", "enterprises", "traders", "co", "company", "retail", "mart", "centre", "center",
    )

    /** Shop names are the same when they share a real word: "SAMPLE FOODS MARKETING ..." and "Sample Foods Ltd". */
    fun namesMatch(a: String?, b: String?): Boolean {
        fun words(s: String?) = s.orEmpty().lowercase().split(Regex("""[^a-z]+""")).filter { it.length >= 3 && it !in common }.toSet()
        val x = words(a)
        val y = words(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x.any { w -> y.any { v -> w == v || (w.length >= 5 && v.length >= 5 && (w.startsWith(v.take(5)) || v.startsWith(w.take(5)))) } }
    }
}
