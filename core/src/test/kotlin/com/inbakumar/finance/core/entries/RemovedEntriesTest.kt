package com.inbakumar.finance.core.entries

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RemovedEntriesTest {
    private fun entry(key: String, paise: Long = 10_000, time: Long = 1_000_000, last4: String? = "1234") = RemovedEntries.Entry(
        key = key, timeMillis = time, amountPaise = paise, kind = "EXPENSE", rawType = "debit",
        accountLast4 = last4, origin = "sms", removedAtMillis = time + 1,
    )

    @Test
    fun theSameMoneyIsCoveredByKeyOrByAmountTimeAndCard() {
        val list = listOf(entry("a"))
        assertTrue(RemovedEntries.covers(list, "a", 1, 0, null))
        assertTrue(RemovedEntries.covers(list, null, 10_000, 1_000_000 + 5 * 60_000, "x234"))
        assertTrue(RemovedEntries.covers(list, null, 10_000, 1_000_000, null))
        assertFalse(RemovedEntries.covers(list, null, 10_001, 1_000_000, "1234"))
        assertFalse(RemovedEntries.covers(list, null, 10_000, 1_000_000 + 11 * 60_000, "1234"))
        assertFalse(RemovedEntries.covers(list, null, 10_000, 1_000_000, "9999"))
    }

    @Test
    fun undoTakesItOutAndTheListKeepsItsSize() {
        var list = emptyList<RemovedEntries.Entry>()
        repeat(RemovedEntries.MAX + 5) { list = RemovedEntries.with(list, entry("k$it")) }
        assertEquals(RemovedEntries.MAX, list.size)
        assertEquals("k5", list.first().key)
        list = RemovedEntries.with(list, entry("k9", paise = 5))
        assertEquals(1, list.count { it.key == "k9" })
        list = RemovedEntries.without(list, "k9")
        assertFalse(list.any { it.key == "k9" })
        val back = RemovedEntries.fromJson(RemovedEntries.toJson(list))
        assertEquals(list, back)
        assertEquals(emptyList(), RemovedEntries.fromJson("not json"))
    }
}
