package com.inbakumar.finance.app.upgrade

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.data.BILL_EMAIL
import com.inbakumar.finance.app.data.BILL_SMS
import com.inbakumar.finance.app.data.BillEntity
import com.inbakumar.finance.app.data.ORIGIN_MANUAL
import com.inbakumar.finance.app.data.PayeeRuleEntity
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.app.data.oneEach
import com.inbakumar.finance.core.accounts.AccountKind
import com.inbakumar.finance.core.accounts.MyAccount
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/*
 * Run by CI's upgrade check only, never in the normal device tests: the build Don has (1.0.0) wrote
 * made-up data with its own test, then this release build was installed over it and opened. This checks
 * that every row is still there, then that 1.1's rules work on that upgraded data in the shape Don's has:
 * a loan account shown with 3 digits, its EMI also leaving the savings account, a SIP, and one card bill
 * arriving from both an SMS and an email. Made-up data only. The numbers match BackupStep1WriteTest.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeCheckTest {
    @Test
    fun dataFromTheLastReleaseIsKeptAndCountedTheNewWay() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FinanceApp>()
        val repo = app.repository
        val db = repo.database()
        assertEquals("transactions written by the last release", 250, db.transactions().count().first())
        assertEquals(8_000_00L, db.budgets().allNow().single().monthlyPaise)
        assertEquals(60_000_00L, db.budgets().monthlyChanges().first().single().amountPaise)
        assertEquals("Edited shop", db.edits().find("key")?.merchant)
        db.rules().upsertPayeeRule(PayeeRuleEntity("sample shop 1", "Sample shop 1", 1))
        assertTrue(db.rules().payeeRulesNow().any { it.payeeKey == "sample shop 1" })
        db.rules().deletePayeeRule("sample shop 1")

        // 1.1 on the upgraded data: a loan account saved with 3 digits.
        repo.saveMyAccount(MyAccount("loan-test", "Test loan", kind = AccountKind.LOAN.name, bank = "TESTBANK", last4 = "321"))
        val t0 = 1_767_000_000_000L
        fun row(last4: String, merchant: String?, amount: Long, at: Long) = TransactionEntity(
            sourceRow = 0, timeMillis = at, amountPaise = amount, currency = "INR", kind = "EXPENSE", rawType = "EXPENSE",
            bank = "TESTBANK", accountLast4 = last4, merchant = merchant, note = null, category = null,
            referenceNo = null, fromSms = true, origin = ORIGIN_MANUAL,
        )
        db.transactions().insertAll(
            listOf(
                row("XX321", null, 25_000_00, t0),
                row("0000", "ACH D- TESTBANK LOAN", 25_000_00, t0 + 86_400_000L),
                row("0000", "BSE STAR MF", 5_000_00, t0 + 2 * 86_400_000L),
            ),
        )
        repo.applyRulesNow()
        val kinds = db.transactions().autoKindRows().filter { it.timeMillis >= t0 }.associate { it.merchant to it.kind }
        assertEquals("EMI on the loan account", "LOAN_EMI", kinds[null])
        assertEquals("the savings copy of the EMI counts once", "TRANSFER", kinds["ACH D- TESTBANK LOAN"])
        assertEquals("a SIP is money invested", "INVESTED", kinds["BSE STAR MF"])
        // The 250 rows from the last release keep their types.
        assertEquals(225, db.transactions().autoKindRows().count { it.merchant?.startsWith("Sample shop") == true && it.kind == "EXPENSE" })

        // One card bill from an SMS and from an email shows once, and Mark paid closes both copies.
        val due = java.time.LocalDate.now().plusDays(10).toEpochDay()
        fun bill(name: String, last4: String?, source: String) = BillEntity(
            autoKey = "test-" + name, name = name, billType = "CARD", accountLast4 = last4, amountPaise = 12_000_00,
            intervalMonths = 1, dueDay = java.time.LocalDate.ofEpochDay(due).dayOfMonth, nextDueEpochDay = due,
            lastPaidDueEpochDay = null, lastPaidAtMillis = null, source = source, edited = false, active = true, updatedAtMillis = 1,
        )
        val smsId = db.bills().insert(bill("TESTBANK card ••4242", "4242", BILL_SMS))
        db.bills().insert(bill("Testbank Bank Card bill", null, BILL_EMAIL))
        val shown = db.bills().allNow().oneEach().filter { it.autoKey?.startsWith("test-") == true }
        assertEquals("one bill, shown once", 1, shown.size)
        repo.markBillPaid(smsId)
        assertTrue("both copies marked paid", db.bills().allNow().filter { it.autoKey?.startsWith("test-") == true }.all { it.nextDueEpochDay > due })
    }
}
