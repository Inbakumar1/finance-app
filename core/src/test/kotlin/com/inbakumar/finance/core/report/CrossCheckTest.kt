package com.inbakumar.finance.core.report

import com.inbakumar.finance.core.report.CrossCheck.Item
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Made-up amounts and times. */
class CrossCheckTest {
    private val t = 1_800_000_000_000L
    private val min = 60_000L
    private val day = 86_400_000L

    @Test fun sameSmsInBothAppsPairsAndTheRestIsListed() {
        val mine = listOf(Item(t, 100), Item(t + 5 * min, 250), Item(t + 3 * day, 999))
        val other = listOf(Item(t + 1 * min, 100), Item(t + 6 * min, 250), Item(t + 9 * day, 999), Item(t, 40))
        val r = CrossCheck.compare(mine, other)
        assertEquals(2, r.paired)
        assertEquals(listOf(2), r.onlyMine)
        assertEquals(listOf(2, 3), r.onlyOther)
    }

    @Test fun anEntryTypedADayLaterStillPairsButEachPairsOnce() {
        val mine = listOf(Item(t, 500), Item(t + 1 * min, 500))
        val other = listOf(Item(t + day, 500))
        val r = CrossCheck.compare(mine, other)
        assertEquals(1, r.paired)
        assertEquals(1, r.onlyMine.size)
        assertEquals(emptyList<Int>(), r.onlyOther)
    }

    @Test fun closeMatchesWinOverNearOnes() {
        // The first of mine is near the second of other; the second of mine is a close match for it.
        val mine = listOf(Item(t, 300), Item(t + day, 300))
        val other = listOf(Item(t + day + 2 * min, 300))
        val r = CrossCheck.compare(mine, other)
        assertEquals(listOf(0), r.onlyMine)
    }
}
