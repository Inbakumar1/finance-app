package com.inbakumar.finance.core.questions

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** C2 (0.10.0): double charges and fees. Synthetic entries only. */
class QuestionFinderC2Test {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = 1_800_000_000_000L
    private fun e(id: Long, minutesAgo: Long, paise: Long, shop: String?) =
        QEntry(id, now - minutesAgo * 60_000, paise, "EXPENSE", shop, "Food", "sms", "1111")

    private fun find(vararg es: QEntry) = QuestionFinder.find(es.toList(), emptySet(), emptyMap(), emptyMap(), emptyList(), now, zone, limit = 10)

    @Test fun sameChargeTwiceIsAsked() {
        val q = find(e(1, 30, 45_000, "Demo Cafe"), e(2, 25, 45_000, "DEMO CAFE")).single { it.kind == QuestionKind.DOUBLE_CHARGE }
        assertEquals(2L, q.entryId)
        assertEquals(1L, q.otherId)
    }

    @Test fun chargesFarApartAreNotAsked() {
        assertTrue(find(e(1, 300, 45_000, "Demo Cafe"), e(2, 25, 45_000, "Demo Cafe")).none { it.kind == QuestionKind.DOUBLE_CHARGE })
    }

    @Test fun feesAreAsked() {
        assertEquals(1, find(e(1, 30, 59_000, "Late Payment Fee")).count { it.kind == QuestionKind.FEE })
        assertTrue(find(e(1, 30, 59_000, "Mobile Recharge")).none { it.kind == QuestionKind.FEE })
    }
}
