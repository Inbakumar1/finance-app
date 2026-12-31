package com.inbakumar.finance.core.questions

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId

/** Made-up entries only. */
class QuestionFinderTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val now = 1_800_000_000_000L
    private val day = 86_400_000L

    private fun e(id: Long, ago: Long, paise: Long, shop: String?, cat: String?, origin: String = "sms", kind: String = "EXPENSE") =
        QEntry(id, now - ago * day, paise, kind, shop, cat, origin, "0000")

    private fun find(entries: List<QEntry>, answered: Set<String> = emptySet(), usual: Map<String, Pair<String, Double>> = emptyMap(), typical: Map<String, Long> = emptyMap()) =
        QuestionFinder.find(entries, answered, usual, typical, listOf("Food", "Fuel", "Shopping"), now, zone, limit = 20)

    @Test fun noShopAsksSpendOrTransfer() {
        val q = find(listOf(e(1, 1, 50_000, null, null))).single()
        assertEquals(QuestionKind.SPEND_OR_TRANSFER, q.kind)
        assertEquals(listOf("SPEND", "TRANSFER", "CARD_BILL", "LOAN_EMI", "INVESTED"), q.answers.map { it.code })
    }

    @Test fun newShopIsAskedOnceWithSuggestions() {
        val qs = find(listOf(e(1, 1, 10_000, "Corner Shop", null), e(2, 2, 20_000, "corner shop", "Misc")))
        assertEquals(1, qs.size)
        assertEquals("shop:corner shop", qs[0].key)
        assertEquals("CATEGORY:Food", qs[0].answers[0].code)
        assertEquals("PICK", qs[0].answers.last().code)
    }

    @Test fun answeredQuestionsAreNotAskedAgain() {
        assertTrue(find(listOf(e(1, 1, 50_000, null, null)), answered = setOf("kind:1")).isEmpty())
    }

    @Test fun manualAndBankSameAmountIsAskedAsTwice() {
        val qs = find(listOf(e(1, 1, 30_000, "Cafe", "Food", origin = "manual"), e(2, 1, 30_000, "CAFE LTD", "Food")))
        assertEquals(QuestionKind.SAME_SPEND_TWICE, qs.single().kind)
        assertEquals(2L, qs.single().otherId)
    }

    @Test fun bigSpendAndUnusualCategoryAndFutureDate() {
        val qs = find(
            listOf(e(1, 1, 1_000_000, "Store", "Food"), e(2, 2, 40_000, "Petrol Pump", "Food"), e(3, -3, 10_000, "Shop", "Food")),
            usual = mapOf("petrol pump" to ("Fuel" to 0.9)),
            typical = mapOf("Food" to 50_000L),
        )
        val kinds = qs.map { it.kind }
        assertEquals(listOf(QuestionKind.FUTURE_DATE, QuestionKind.UNUSUAL_CATEGORY, QuestionKind.BIG_SPEND), kinds)
        assertEquals("Fuel", qs[1].usualCategory)
    }

    @Test fun oldEntriesAreLeftAloneAndAtMostThreeShow() {
        assertTrue(find(listOf(e(1, 90, 50_000, null, null))).isEmpty())
        val many = (1L..9L).map { e(it, it, 50_000 + it, null, null) }
        assertEquals(3, QuestionFinder.find(many, emptySet(), emptyMap(), emptyMap(), emptyList(), now, zone).size)
    }

    @Test fun onlyThisMonthIsAskedAbout() {
        val many = (1L..9L).map { e(it, it, 50_000 + it, null, null) }
        // A start 4 days back leaves only the entries from the last 4 days.
        val since = now - 4 * 86_400_000L - 1
        val qs = QuestionFinder.find(many, emptySet(), emptyMap(), emptyMap(), emptyList(), now, zone, limit = 20, sinceMillis = since)
        assertTrue(qs.isNotEmpty())
        assertTrue(qs.all { it.entryId <= 4 })
    }

    @Test fun mediansAndUsualCategories() {
        assertEquals(mapOf("Food" to 300L), QuestionFinder.medians((1..5).map { "Food" to it * 100L } + ("Fuel" to 5L)))
        val usual = QuestionFinder.usualCategories(listOf(Triple("Shop", "Food", 4), Triple("shop", "Fuel", 1), Triple("Rare", "Food", 1)))
        assertEquals("Food", usual["shop"]?.first)
        assertEquals(0.8, usual["shop"]!!.second, 0.001)
        assertEquals(null, usual["rare"])
    }
}
