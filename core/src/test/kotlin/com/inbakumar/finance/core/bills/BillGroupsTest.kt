package com.inbakumar.finance.core.bills

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BillGroupsTest {
    private val due = 20_000L
    private fun face(id: Long, name: String, last4: String?, amount: Long? = 233_800, dueDay: Long = due) =
        BillGroups.Face(id, name, last4, dueDay, amount)

    @Test fun threeNamesForOneCardBillBecomeOne() {
        val groups = BillGroups.group(
            listOf(
                face(1, "ACME card bill ••4242", "4242"),
                face(2, "Acme Bank card ••4242", "4242"),
                face(3, "Acme Bank Card bill", null),
                face(4, "ZETA card bill ••7070", "7070", amount = 1_200_000),
            ),
        )
        assertEquals(2, groups.size)
        assertEquals(listOf(1L, 2L, 3L), groups[0].map { it.id })
    }

    @Test fun twoCardsOfOneBankStayApart() {
        assertFalse(BillGroups.same(face(1, "ORBIT card bill", "1111"), face(2, "ORBIT card bill", "2222")))
    }

    @Test fun differentDueDatesStayApart() {
        assertFalse(BillGroups.same(face(1, "AXIS card bill", "7710"), face(2, "AXIS card bill", "7710", dueDay = due + 30)))
    }

    @Test fun aCopyWithoutDigitsNeedsTheSameAmount() {
        assertTrue(BillGroups.same(face(1, "NOVA card bill", "6060"), face(2, "Nova card", null)))
        assertFalse(BillGroups.same(face(1, "NOVA card bill", "6060"), face(2, "Nova card", null, amount = 99)))
    }

    @Test fun threeDigitNumbersMatchTheirFourDigitForm() {
        assertTrue(BillGroups.same(face(1, "Acme loan", "321"), face(2, "Acme loan", "9321")))
    }
}
