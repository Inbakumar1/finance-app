package com.inbakumar.finance.core.wealth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** Every figure here is made up. */
class PlansTest {
    private val today = LocalDate.of(2030, 1, 15)

    @Test fun aGoalSaysWhatIsSavedAndWhatToPutAsideEachMonth() {
        val g = Goal("g", "Sample goal", 12_00_000_00, LocalDate.of(2032, 1, 15).toEpochDay(), holdingIds = listOf("h"), growthPercent = 0.0)
        val s = Plans.goal(g, mapOf("h" to 2_40_000_00), emptyMap(), today)
        assertEquals(2_40_000_00, s.savedPaise)
        assertEquals(24, s.monthsLeft)
        assertEquals(40_000_00, s.monthlyNeededPaise)
        assertEquals(20, s.percent)
        assertTrue(Plans.goal(g, mapOf("h" to 2_40_000_00), emptyMap(), today, investedPerMonthPaise = 50_000_00).onTrack)
    }

    @Test fun freedomNumberIsYearsOfSpend() {
        val f = Plans.freedom(FreedomPlan(byYear = 2040), 6_00_000_00, 60_00_000_00, 50_000_00, today)
        assertEquals(1_80_00_000_00, f.numberPaise)
        assertEquals(33, f.percent)
        assertTrue(f.yearsToFreedom != null)
        assertTrue(f.monthlyNeededPaise != null)
    }

    @Test fun taxTallyCountsSavingsAndPremiums() {
        val lines = Plans.taxTally(
            listOf("PPF deposit" to 50_000_00, "Sample ELSS tax saver" to 30_000_00, "NPS tier 1" to 20_000_00, "Index fund" to 90_000_00),
            listOf(Policy("p", "Health plan", PolicyKind.HEALTH, 18_000_00, 12, 0, 10_00_000_00)),
            10_000_00,
        )
        assertEquals(90_000_00, lines.first { it.section == "80C" }.usedPaise)
        assertEquals(60_000_00, lines.first { it.section == "80C" }.leftPaise)
        assertEquals(20_000_00, lines.first { it.section == "80CCD(1B)" }.usedPaise)
        assertEquals(18_000_00, lines.first { it.section == "80D" }.usedPaise)
    }

    @Test fun prepayingALoanSavesInterestAndCoverIsChecked() {
        val loan = Loan("l", "Sample loan", 20_00_000_00, 10.5, 26_993_00, LocalDate.of(2028, 1, 5).toEpochDay(), 120)
        val a = Plans.loanAdvice(loan, today)!!
        assertTrue(a.savedPaise > 0)
        assertTrue(a.monthsSooner > 0)
        val c = Plans.coverCheck(listOf(Policy("t", "Job cover", PolicyKind.TERM, 0, 12, 0, 50_00_000_00, fromEmployer = true)), 20_00_000_00)
        assertTrue(c.first { it.kind == PolicyKind.TERM }.short)
        assertTrue(c.first { it.kind == PolicyKind.HEALTH }.short)
    }
}
