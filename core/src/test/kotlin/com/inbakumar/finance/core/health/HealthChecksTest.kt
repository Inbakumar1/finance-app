package com.inbakumar.finance.core.health

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Made-up balances, amounts and times. */
class HealthChecksTest {
    private val t = 1_800_000_000_000L
    private val day = SmsGaps.DAY

    @Test fun balancesExplainedByEntriesShowNoGap() {
        val readings = listOf(BalanceCheck.Reading(t, 10_000_00), BalanceCheck.Reading(t + 2 * day, 9_200_00))
        val moves = listOf(
            BalanceCheck.Move(t, -500_00), // in the first balance already
            BalanceCheck.Move(t + day, -300_00),
            BalanceCheck.Move(t + 2 * day, -500_00), // the SMS that gave the second balance
        )
        assertTrue(BalanceCheck.check(readings, moves).isEmpty())
    }

    @Test fun aMissingSpendShowsAsAGap() {
        val readings = listOf(BalanceCheck.Reading(t, 10_000_00), BalanceCheck.Reading(t + 2 * day, 8_000_00))
        val gaps = BalanceCheck.check(readings, listOf(BalanceCheck.Move(t + day, -1_500_00)))
        assertEquals(1, gaps.size)
        assertEquals(-500_00L, gaps[0].unexplainedPaise)
    }

    @Test fun aRupeeOfRoundingIsNotAGap() {
        val readings = listOf(BalanceCheck.Reading(t, 1_000_00), BalanceCheck.Reading(t + day, 899_50))
        assertTrue(BalanceCheck.check(readings, listOf(BalanceCheck.Move(t + 1, -100_00))).isEmpty())
    }

    @Test fun aLongSilenceFromAChattyBankIsFound() {
        val times = (0 until 20).map { "Bank A" to t + it * day } + ("Bank A" to t + 40 * day)
        val gaps = SmsGaps.find(times, t, t + 41 * day)
        assertEquals(1, gaps.size)
        assertEquals(21L, gaps[0].days)
    }

    @Test fun silenceUpToNowCountsAndQuietBanksAreLeftAlone() {
        val chatty = (0 until 10).map { "Bank A" to t + it * day }
        val quiet = (0 until 3).map { "Bank B" to t + it * 20 * day }
        val gaps = SmsGaps.find(chatty + quiet, t, t + 30 * day)
        assertEquals(listOf("Bank A"), gaps.map { it.bank })
        assertEquals(t + 30 * day, gaps[0].toMillis)
    }

    @Test fun balanceHistoryKeepsOneReadingPerMomentAndTheNewestOnes() {
        var list = emptyList<BalanceHistory.Entry>()
        repeat(BalanceHistory.MAX_PER_ACCOUNT + 5) { list = BalanceHistory.with(list, BalanceHistory.Entry("1111", t + it, balancePaise = it.toLong())) }
        list = BalanceHistory.with(list, BalanceHistory.Entry("1111", t + 10, balancePaise = 1))
        assertEquals(BalanceHistory.MAX_PER_ACCOUNT, list.size)
        assertEquals(list, BalanceHistory.fromJson(BalanceHistory.toJson(list)))
        assertTrue(BalanceHistory.fromJson("oops").isEmpty())
    }

    @Test fun changeLogKeepsTheNewestInOrder() {
        var log = emptyList<ChangeLog.Entry>()
        repeat(ChangeLog.MAX + 3) { log = ChangeLog.with(log, ChangeLog.Entry(t + it, ChangeLog.AUTO, "Read bank SMS")) }
        log = ChangeLog.with(log, ChangeLog.Entry(t - 1, ChangeLog.YOU, "Changed a category"))
        assertEquals(ChangeLog.MAX, log.size)
        assertEquals(t + ChangeLog.MAX + 2, log.last().atMillis)
        assertEquals(log, ChangeLog.fromJson(ChangeLog.toJson(log)))
    }
}
