package com.inbakumar.finance.core.questions

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** UI2 (0.18.0): a spend the bank named only in code gets one question. Synthetic entries only. */
class QuestionFinderUnknownShopTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = 1_800_000_000_000L
    private fun e(id: Long, shop: String?, origin: String = "sms") =
        QEntry(id, now - id * 60_000, 25_000, "EXPENSE", shop, "Food", origin, "1111")

    private fun find(vararg es: QEntry) = QuestionFinder.find(es.toList(), emptySet(), emptyMap(), emptyMap(), emptyList(), now, zone, limit = 10)

    @Test fun shopNamedOnlyInCodeIsAskedOnce() {
        val qs = find(e(1, "demo.payee123@upi"), e(2, "demo.payee123@upi")).filter { it.kind == QuestionKind.UNKNOWN_SHOP }
        assertEquals(1, qs.size)
        assertEquals(listOf(QuestionFinder.EDIT, QuestionFinder.KEEP), qs.single().answers.map { it.code })
    }

    @Test fun namedShopsAndOwnEntriesAreNotAsked() {
        assertTrue(find(e(1, "Demo Cafe")).none { it.kind == QuestionKind.UNKNOWN_SHOP })
        assertTrue(find(e(1, "demo.payee123@upi", origin = "manual")).none { it.kind == QuestionKind.UNKNOWN_SHOP })
    }
}
