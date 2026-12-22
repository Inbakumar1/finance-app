package com.inbakumar.finance.core.ilakya

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Made-up emails and summaries; card digits are invented. */
class IlakyaFilesTest {
    private val NOW = java.time.OffsetDateTime.parse("2026-12-13T09:00:00+05:30").toInstant().toEpochMilli()

    private val zone = ZoneId.of("Asia/Kolkata")

    /** Refunds and bills are read (N17); duplicate ids, huge amounts and old entries are left out (E15). */
    @Test fun refundsBillsAndChecks() {
        val text = """
            {"emails": [
              {"id": "a", "time": "2026-12-12T09:30:00+05:30", "amount": 100},
              {"id": "a", "time": "2026-12-12T09:31:00+05:30", "amount": 100},
              {"id": "b", "time": "2026-12-12T09:30:00+05:30", "amount": 5000000},
              {"id": "c", "time": "2026-08-01T09:30:00+05:30", "amount": 100}
            ],
             "refunds": [{"id": "r1", "time": "2026-12-11T10:00:00+05:30", "amount": 299, "merchant": "Demo Shop"}],
             "bills": [{"id": "b1", "name": "Card bill", "bank": "Demo Bank", "amount": 5000, "due": "2026-12-25"},
                       {"id": "b2", "name": "No date"}]}
        """.trimIndent()
        val f = IlakyaFiles.parseInbox(text, NOW)
        assertEquals(1, f.emails.size)
        assertEquals(29_900L, f.refunds.single().amountPaise)
        assertEquals("Demo Bank Card bill", f.bills.single().name)
        assertEquals(4, f.skipped)
    }

    @Test fun emailsAreReadMaskedAndChecked() {
        val text = """
            {"emails": [
              {"id": "m1", "time": "2026-12-12T09:30:00+05:30", "amount": 735.0, "cardLast4": "XX1234",
               "merchant": "Paytm Store 9876543210", "items": ["Notebook"], "rewardPoints": 8, "extra": 1},
              {"id": "", "time": "2026-12-12T09:30:00+05:30", "amount": 5},
              {"id": "m3", "time": "yesterday", "amount": 5},
              {"id": "m4", "time": "2026-12-12T09:30:00+05:30", "amount": 0}
            ]}
        """.trimIndent()
        val emails = IlakyaFiles.parseEmails(text, NOW)
        assertEquals(1, emails.size)
        val e = emails.single()
        assertEquals(73_500L, e.amountPaise)
        assertEquals("1234", e.last4)
        assertEquals("Paytm Store", e.merchant)
        assertEquals("From email. Items: Notebook. Reward points: 8", IlakyaFiles.noteFor(e))
        assertTrue(IlakyaFiles.parseEmails("not json").isEmpty())
    }

    @Test fun emailMatchesTheClosestSameAmountSpendOnTheSameCard() {
        val e = IlakyaFiles.parseEmails(
            """{"emails":[{"id":"m1","time":"2026-12-12T09:30:00+05:30","amount":735,"cardLast4":"1234"}]}""",
            NOW,
        ).single()
        val t = e.timeMillis
        val candidates = listOf(
            MatchCandidate(1, t - 2 * 3_600_000L, 73_500, "1234"),
            MatchCandidate(2, t + 60_000L, 73_500, "1234"),
            MatchCandidate(3, t, 73_500, "9999"),
            MatchCandidate(4, t, 82_000, "1234"),
        )
        // Second audit Y9: two spends on the same card fit, so it attaches to neither.
        assertNull(IlakyaFiles.match(e, candidates))
        assertEquals(IlakyaFiles.EmailMatch.Several(2), IlakyaFiles.matchOutcome(e, candidates))
        assertEquals(2L, IlakyaFiles.match(e, candidates.drop(1)))
        assertNull(IlakyaFiles.match(e, listOf(MatchCandidate(5, t + 5 * 3_600_000L, 73_500, null))))
    }

    @Test fun aMissingCardMatchesOnlyWhenOneSpendFits() {
        val e = IlakyaFiles.parseEmails(
            """{"emails":[{"id":"m2","time":"2026-12-12T09:30:00+05:30","amount":200}]}""",
            NOW,
        ).single()
        val t = e.timeMillis
        assertEquals(7L, IlakyaFiles.match(e, listOf(MatchCandidate(7, t + 60_000L, 20_000, "1111"))))
        val two = listOf(MatchCandidate(7, t + 60_000L, 20_000, "1111"), MatchCandidate(8, t - 60_000L, 20_000, "2222"))
        assertEquals(IlakyaFiles.EmailMatch.Several(2), IlakyaFiles.matchOutcome(e, two))
    }

    @Test fun summaryHoldsNoCardDigits() {
        val text = IlakyaFiles.summaryJson(
            DailySummary(
                writtenAt = Instant.parse("2026-12-19T23:00:00Z"),
                monthName = "December 2026",
                moneyInPaise = 10_000_000, moneyOutPaise = 4_500_000, spendCount = 40, yesterdaySpendPaise = 120_000,
                topCategories = listOf(SummaryCategory("Food", 900_000)),
                budgets = listOf(SummaryBudget("Food", 1_500_000, 900_000)),
                billsDueSoon = listOf(SummaryBill("HDFC Credit Card XX1234", 500_000, LocalDate.of(2026, 12, 25))),
                subscriptionsDueSoon = listOf(SummarySubscription("NETFLIX", 19_900, LocalDate.of(2026, 12, 22), false)),
                reminders = listOf(SummaryReminder("reward points expiring", "HDFC Bank", LocalDate.of(2026, 12, 18))),
            ),
            zone,
        )
        assertFalse(text.contains("1234"))
        assertTrue(text.contains("\"moneyIn\": 100000.0"))
        assertTrue(text.contains("2026-12-20T04:30:00+05:30"))
        assertTrue(text.contains("reward points expiring"))
    }
}
