package com.inbakumar.finance.core.bills

import com.inbakumar.finance.core.bills.BillPaymentMatch.Bill
import com.inbakumar.finance.core.bills.BillPaymentMatch.Payment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Synthetic bills and payments only. */
class BillPaymentMatchTest {
    private val due = 20_000L

    @Test fun cardPaymentOnSameCardClosesTheBill() {
        val bills = listOf(Bill(1, "Demo Bank card ••1111", "CARD", "1111", 1_000_000, due))
        val pays = listOf(Payment(9, due - 3, 1_000_000, "CARD_PAYMENT", "1111", null))
        val r = BillPaymentMatch.match(bills, pays).single()
        assertTrue(r.full)
        assertEquals(1_000_000, r.paidPaise)
    }

    @Test fun partPaymentIsNotFull() {
        val bills = listOf(Bill(1, "Demo Bank card", "CARD", "1111", 1_000_000, due))
        val pays = listOf(Payment(9, due - 3, 400_000, "CARD_PAYMENT", "1111", null))
        assertFalse(BillPaymentMatch.match(bills, pays).single().full)
    }

    @Test fun bankSidePaymentOfTheSameAmountCounts() {
        val bills = listOf(Bill(1, "Demo Bank card", "CARD", "1111", 1_000_000, due))
        val pays = listOf(Payment(9, due - 1, 1_000_000, "CARD_PAYMENT", "7777", null))
        assertTrue(BillPaymentMatch.match(bills, pays).single().full)
    }

    @Test fun otherBillMatchesShopNameAndAmount() {
        val bills = listOf(Bill(1, "Demotel mobile bill", "MOBILE BILL", null, 59_900, due))
        val pays = listOf(
            Payment(8, due - 2, 59_900, "EXPENSE", null, "Grocery Mart"),
            Payment(9, due - 1, 59_900, "EXPENSE", null, "DEMOTEL PREPAID"),
        )
        assertEquals(9L.let { 59_900L }, BillPaymentMatch.match(bills, pays).single().paidPaise)
    }

    @Test fun paymentOutsideTheWindowDoesNotCount() {
        val bills = listOf(Bill(1, "Demo Bank card", "CARD", "1111", 1_000_000, due))
        val pays = listOf(Payment(9, due - 45, 1_000_000, "CARD_PAYMENT", "1111", null))
        assertTrue(BillPaymentMatch.match(bills, pays).isEmpty())
    }
}
