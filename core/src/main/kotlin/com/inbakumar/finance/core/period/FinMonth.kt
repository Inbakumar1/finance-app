package com.inbakumar.finance.core.period

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Don's spending month, which can start on any day from 1 to 28 (Settings > Month start day),
 * for example on salary day. With start day 25, "December" runs from 25 December to 24 January.
 * With start day 1 every function here gives the calendar month.
 */
object FinMonth {
    const val MIN_DAY = 1
    const val MAX_DAY = 28

    fun clampDay(startDay: Int): Int = startDay.coerceIn(MIN_DAY, MAX_DAY)

    /** First day of [month]'s spending period. */
    fun start(month: YearMonth, startDay: Int): LocalDate = month.atDay(clampDay(startDay))

    /** First day after [month]'s period: the next period's start. */
    fun endExclusive(month: YearMonth, startDay: Int): LocalDate = start(month.plusMonths(1), startDay)

    /** The spending month [date] falls in. */
    fun of(date: LocalDate, startDay: Int): YearMonth {
        val ym = YearMonth.from(date)
        return if (date.isBefore(start(ym, startDay))) ym.minusMonths(1) else ym
    }

    fun of(millis: Long, zone: ZoneId, startDay: Int): YearMonth = of(Instant.ofEpochMilli(millis).atZone(zone).toLocalDate(), startDay)

    /** Days in [month]'s period. */
    fun length(month: YearMonth, startDay: Int): Int = ChronoUnit.DAYS.between(start(month, startDay), endExclusive(month, startDay)).toInt()

    /** [date]'s day within its period, 1 for the first day. */
    fun dayIndex(date: LocalDate, startDay: Int): Int = ChronoUnit.DAYS.between(start(of(date, startDay), startDay), date).toInt() + 1

    /** Days left in [today]'s period, today included. */
    fun daysLeft(today: LocalDate, startDay: Int): Int = (length(of(today, startDay), startDay) - dayIndex(today, startDay) + 1).coerceAtLeast(1)

    /** [month]'s period as epoch millis, start included, end left out. */
    fun bounds(month: YearMonth, zone: ZoneId, startDay: Int): Pair<Long, Long> =
        start(month, startDay).atStartOfDay(zone).toInstant().toEpochMilli() to
            endExclusive(month, startDay).atStartOfDay(zone).toInstant().toEpochMilli()

    /** Choices for "Salary can come early": off, or 1 to 3 days before the month starts (#110). */
    val EARLY_CHOICES = listOf(0, 1, 2, 3)

    /**
     * The month a credit counts in (#110). A salary that lands up to [earlyDays] days before a
     * month starts counts in that month, so a salary paid early on the 26th still pays for the
     * month that starts on the 28th. Everything else counts in the month its date falls in.
     * The app's queries use the same rule (TransactionDao.moneyInBetween).
     */
    fun moneyInMonth(date: LocalDate, startDay: Int, isSalary: Boolean, earlyDays: Int): YearMonth {
        val month = of(date, startDay)
        if (!isSalary || earlyDays <= 0) return month
        val next = month.plusMonths(1)
        return if (!date.isBefore(start(next, startDay).minusDays(earlyDays.toLong()))) next else month
    }

    /** Short label for a period that isn't the calendar month: "25 Dec – 24 Jan". */
    /**
     * #121: the calendar month a spending month is named after: the one that holds most of its
     * days. A month that starts on the 26th (26 Nov to 25 Dec) is named December. Only the name
     * changes; the month's key stays [month], so nothing stored moves.
     */
    fun nameMonth(month: YearMonth, startDay: Int): YearMonth {
        val d = clampDay(startDay)
        if (d == 1) return month
        val inStart = month.lengthOfMonth() - d + 1
        val inNext = d - 1
        return if (inNext > inStart) month.plusMonths(1) else month
    }

    fun rangeLabel(month: YearMonth, startDay: Int): String? {
        if (clampDay(startDay) == 1) return null
        val f = java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.ENGLISH)
        return start(month, startDay).format(f) + " – " + endExclusive(month, startDay).minusDays(1).format(f)
    }
}
