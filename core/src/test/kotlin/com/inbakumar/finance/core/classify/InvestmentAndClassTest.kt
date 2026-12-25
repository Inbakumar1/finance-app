package com.inbakumar.finance.core.classify

import com.inbakumar.finance.core.model.TxnKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InvestmentAndClassTest {
    @Test fun investmentPayeesAreFound() {
        assertTrue(InvestmentRule.isInvestment("BSE STAR MF", null))
        assertTrue(InvestmentRule.isInvestment("Zerodha Broking", null))
        assertTrue(InvestmentRule.isInvestment("INDIAN CLEARING CORP", null))
        assertTrue(InvestmentRule.isInvestment(null, "SIP instalment debited"))
        assertTrue(InvestmentRule.isInvestment("NPS TRUST", null))
        assertTrue(InvestmentRule.isInvestment("PPF deposit", null))
        assertTrue(InvestmentRule.isInvestment("Groww", null))
    }

    @Test fun ordinaryShopsAreNotInvestments() {
        assertFalse(InvestmentRule.isInvestment("Sipping Cafe", null))
        assertFalse(InvestmentRule.isInvestment("Amazon", "order"))
        assertFalse(InvestmentRule.isInvestment("Snapdeal", null))
        assertFalse(InvestmentRule.isInvestment(null, null))
    }

    @Test fun newKindsAreMoneyOutButNotSpends() {
        assertFalse(TxnKind.LOAN_EMI.isSpend)
        assertFalse(TxnKind.INVESTED.isSpend)
        assertTrue(TxnKind.LOAN_EMI.isCommitted)
        assertTrue(TxnKind.INVESTED.isCommitted)
        assertFalse(TxnKind.EXPENSE.isCommitted)
    }

    @Test fun categoriesGetDefaultClasses() {
        assertEquals(Regularity.REGULAR, DefaultClasses.forCategory("Groceries"))
        assertEquals(Regularity.REGULAR, DefaultClasses.forCategory("Fuel"))
        assertEquals(Regularity.REGULAR, DefaultClasses.forCategory("Bills & Utilities"))
        assertEquals(Regularity.REGULAR, DefaultClasses.forCategory("School fees"))
        assertEquals(Regularity.EXCEPTIONAL, DefaultClasses.forCategory("Travel"))
        assertEquals(Regularity.EXCEPTIONAL, DefaultClasses.forCategory("Electronics"))
        assertEquals(Regularity.EXCEPTIONAL, DefaultClasses.forCategory("Gifts"))
        assertNull(DefaultClasses.forCategory("Misc"))
        assertNull(DefaultClasses.forCategory("Uncategorised"))
        assertNull(DefaultClasses.forCategory("Shopping"))
        assertNull(DefaultClasses.forCategory(null))
    }

    @Test fun travelShopsAreFound() {
        assertTrue(DefaultClasses.isTravelShop("Questtraveli"))
        assertTrue(DefaultClasses.isTravelShop("IRCTC"))
        assertTrue(DefaultClasses.isTravelShop("Sunrise Tours"))
        assertTrue(DefaultClasses.isTravelShop("Air India"))
        assertFalse(DefaultClasses.isTravelShop("Airtel"))
        assertFalse(DefaultClasses.isTravelShop("Fairprice"))
        assertFalse(DefaultClasses.isTravelShop(null))
    }
}
