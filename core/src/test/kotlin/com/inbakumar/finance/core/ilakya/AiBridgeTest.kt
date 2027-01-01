package com.inbakumar.finance.core.ilakya

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AiBridgeTest {
    @Test
    fun onlySureAnswersToOpenQuestionsWithOwnCategories() {
        val answers = AiBridge.Answers(
            categories = listOf(
                AiBridge.CategoryAnswer("s1", "food", true),
                AiBridge.CategoryAnswer("s2", "Made Up", true),
                AiBridge.CategoryAnswer("s3", "Fuel", false),
                AiBridge.CategoryAnswer("closed", "Fuel", true),
            ),
            names = listOf(AiBridge.NameAnswer("n1", "Corner Bakery", true), AiBridge.NameAnswer("n2", "12345678", true)),
            pairs = listOf(AiBridge.PairAnswer(7, true, true), AiBridge.PairAnswer(8, false, true), AiBridge.PairAnswer(9, true, false)),
        )
        val plan = AiBridge.plan(answers, listOf("Food", "Fuel"), setOf("s1", "s2", "s3"), setOf("n1", "n2"), setOf(7, 9))
        assertEquals(mapOf("s1" to "Food"), plan.categories)
        assertEquals(mapOf("n1" to "Corner Bakery"), plan.names)
        assertEquals(mapOf(7L to true), plan.pairs)
        assertEquals(3, plan.size)
    }

    @Test
    fun theEmailFileCarriesUnitsPricesAndAnswers() {
        val now = java.time.LocalDate.of(2027, 1, 20).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        val f = IlakyaFiles.parseInbox(
            """
            {"allotments":[{"id":"x1","code":"FUND-A","name":"Fund A","kind":"debt fund","units":12.5,"amount":1000,"date":"2027-01-18"},
                           {"id":"","code":"FUND-B","units":1,"amount":1,"date":"2027-01-18"}],
             "prices":[{"code":"fund-a","price":81.25,"date":"2027-01-19"},{"code":"bad","price":0,"date":"2027-01-19"}],
             "ai":{"categories":[{"shop":"s1","category":"Food","sure":true}],"duplicates":[{"pair":3,"same":true,"sure":true}]}}
            """.trimIndent(),
            now,
        )
        assertEquals(1, f.allotments.size)
        assertEquals(com.inbakumar.finance.core.wealth.HoldingKind.DEBT_FUND, f.allotments[0].kind)
        assertEquals(100_000, f.allotments[0].amountPaise)
        assertEquals(1, f.prices.size)
        assertEquals("FUND-A", f.prices[0].code)
        assertEquals(8_125, f.prices[0].pricePaise)
        assertEquals(2, f.skipped)
        assertEquals(1, f.ai?.categories?.size)
        assertTrue(f.ai?.pairs?.single()?.same == true)
    }
}
