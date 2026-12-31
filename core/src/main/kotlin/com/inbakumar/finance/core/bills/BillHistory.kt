package com.inbakumar.finance.core.bills

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * 1.1.1: each SMS bill's last few amounts by due date, kept on the phone only. Bills shows the last 6
 * inside each bill (owed from 1.1), and flags a bill well above its usual (E9, bill hike).
 */
object BillHistory {
    @Serializable
    data class Point(val dueEpochDay: Long, val amountPaise: Long)

    const val KEEP = 6

    /** A bill is flagged when it is this much above the average of the earlier ones (20%). */
    const val HIKE_PERCENT = 20

    /** [points] with this due date's amount set (a later SMS for the same date replaces it), newest [KEEP]. */
    fun record(points: List<Point>, dueEpochDay: Long, amountPaise: Long?): List<Point> {
        if (amountPaise == null || amountPaise <= 0) return points
        return (points.filterNot { it.dueEpochDay == dueEpochDay } + Point(dueEpochDay, amountPaise))
            .sortedBy { it.dueEpochDay }.takeLast(KEEP)
    }

    /**
     * How much the newest bill is above the average of the earlier ones, in percent, when that is at least
     * [HIKE_PERCENT] and there are at least two earlier bills to compare with; else null.
     */
    fun hikePercent(points: List<Point>): Int? {
        if (points.size < 3) return null
        val newest = points.maxBy { it.dueEpochDay }
        val earlier = points.filter { it !== newest }
        val avg = earlier.sumOf { it.amountPaise } / earlier.size
        if (avg <= 0) return null
        val pct = ((newest.amountPaise - avg) * 100 / avg).toInt()
        return pct.takeIf { it >= HIKE_PERCENT }
    }

    private val json = Json { ignoreUnknownKeys = true }
    fun fromJson(text: String?): Map<String, List<Point>> =
        text?.let { runCatching { json.decodeFromString<Map<String, List<Point>>>(it) }.getOrNull() } ?: emptyMap()
    fun toJson(map: Map<String, List<Point>>): String = json.encodeToString(map)
}
