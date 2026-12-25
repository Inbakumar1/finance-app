package com.inbakumar.finance.core.accounts

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BalanceLinesTest {
    @Test fun findsListedBanks() {
        assertEquals("9594612612", BalanceLines.forBank("ICICI")?.missedCall)
        assertEquals("BAL", BalanceLines.forBank("State Bank of India")?.smsText)
        assertEquals("18002740110", BalanceLines.forBank("Kotak Mahindra Bank")?.missedCall)
        assertEquals("18004195959", BalanceLines.forBank("AXIS BANK")?.missedCall)
    }

    @Test fun leavesOthersAndCardsOut() {
        assertNull(BalanceLines.forBank("Some Small Bank"))
        assertNull(BalanceLines.forBank("SBI Card"))
        assertNull(BalanceLines.forBank(null))
        assertNull(BalanceLines.forBank("Taxis"))
    }
}
