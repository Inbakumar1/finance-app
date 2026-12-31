package com.inbakumar.finance.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inbakumar.finance.app.data.ORIGIN_IMPORT
import com.inbakumar.finance.app.data.ORIGIN_MANUAL
import com.inbakumar.finance.app.data.SMS_IGNORED
import com.inbakumar.finance.app.data.SmsSeenEntity
import com.inbakumar.finance.app.settings.AppSettings
import com.inbakumar.finance.app.data.TransactionEntity
import com.inbakumar.finance.core.sms.SmsMessage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Bank SMS into the real encrypted database: new spends are added, ones the other app already has are
 * skipped, unreadable money SMS are kept for review, each SMS is read once, and a later the other app
 * import removes the SMS copies it covers. All messages are made up.
 */
@RunWith(AndroidJUnit4::class)
class SmsSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val t = 1_765_000_000_000L
    private val minute = 60_000L

    private fun imported(time: Long, rupees: Long, merchant: String, category: String?, last4: String?) = TransactionEntity(
        sourceRow = 1, timeMillis = time, amountPaise = rupees * 100, currency = "INR", kind = "EXPENSE", rawType = "EXPENSE",
        bank = "HDFC", accountLast4 = last4, merchant = merchant, note = null, category = category, referenceNo = null,
        fromSms = true, origin = ORIGIN_IMPORT,
    )

    private val inbox = listOf(
        // Already in the backup import (same amount and card, a minute apart).
        SmsMessage(1, "VM-HDFCBK-S", "Spent Rs.1,250.00 On HDFC Bank Card 1234 At SWIGGY On 2026-12-18:20:15:31 Bal Rs.45,678.00", t + minute),
        // New, at a merchant seen before: takes that merchant's category.
        SmsMessage(2, "BP-SBICRD", "Rs.300.00 spent on your SBI Credit Card ending 4321 at SWIGGY on 18/12/26.", t + 60 * minute),
        // New, unknown merchant.
        SmsMessage(3, "AD-HDFCBK", "Sent Rs.500.00\nFrom HDFC Bank A/C *1234\nTo ZOMATO LTD\nOn 18/12/26\nRef 612345678901", t + 90 * minute),
        SmsMessage(4, "VM-HDFCBK", "123456 is your OTP for txn of Rs.1,000 at AMAZON on HDFC Bank card 1234.", t + 91 * minute),
        SmsMessage(5, "AX-AXISBK", "Rs 450 txn approved on card 9999 ref 612345678999", t + 92 * minute),
        SmsMessage(6, "+919876543210", "Reached home, call me", t + 93 * minute),
    )

    @Test
    fun readsNewSpendsOnceAndSkipsWhatTheImportHas() = runBlocking {
        // The app's own repository: a second one could make its own key for the same file.
        val repo = (context as FinanceApp).repository
        val db = repo.database()
        db.transactions().insertAll(listOf(imported(t, 1_250, "SWIGGY", "Food", "1234")))

        val first = repo.syncSms(inbox)
        assertEquals(2, first.added)
        assertEquals(1, first.duplicates)
        assertEquals(1, first.notUnderstood)
        assertEquals(3, db.transactions().count().first())

        val swiggy = db.transactions().search("SWIGGY", fromMillis = null, toMillis = null, last4 = null, category = null, minPaise = null, maxPaise = null, limit = 10).first().first { it.origin == "sms" }
        assertEquals("Food", swiggy.category)
        assertEquals("4321", swiggy.accountLast4)

        val unread = db.sms().notUnderstood().first()
        assertEquals(1, unread.size)
        assertFalse("long numbers are masked", unread[0].maskedText!!.contains("612345678999"))

        // Reading the same inbox again adds nothing.
        val again = repo.syncSms(inbox)
        assertEquals(0, again.added + again.duplicates + again.notUnderstood)
        assertEquals(3, db.transactions().count().first())

        // A newer backup file that holds the Zomato spend: its SMS copy is found, to be marked, never deleted (T24).
        db.transactions().insertAll(listOf(imported(t + 90 * minute, 500, "ZOMATO", "Food", "1234")))
        assertEquals(1, db.transactions().smsSurelyInImport().size)
        assertEquals(4, db.transactions().count().first())
        assertTrue(repo.smsReadFrom() >= t)
    }

    /**
     * 0.13.1 (U1): bank SMS that older rules skipped in the last 60 days are read once more. A real spend
     * comes back once; a reminder keeps its row; an older skipped SMS is left alone; nothing doubles on a second read.
     */
    @Test
    fun skippedSpendsComeBackOnce() = runBlocking {
        val repo = (context as FinanceApp).repository
        val db = repo.database()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val spend = SmsMessage(901, "VM-HDFCBK-S", "Spent Rs.450.00 On HDFC Bank Card 1234 At HOTPOT KITCHEN On 2026-12-18", now - 10 * day)
        val reminder = SmsMessage(902, "VM-HDFCBK", "You are eligible for a pre-approved loan of Rs 5,00,000. Apply now.", now - 9 * day)
        val old = SmsMessage(903, "VM-HDFCBK-S", "Spent Rs.650.00 On HDFC Bank Card 1234 At HOTPOT CAFE On 2026-09-01", now - 90 * day)
        db.sms().insert(listOf(spend, reminder, old).map { SmsSeenEntity(it.id, it.timeMillis, "HDFC Bank", SMS_IGNORED, null, null) })
        AppSettings(context).smsRulesVersion = 5
        assertTrue(repo.smsReadFrom(now) <= now - 60 * day)

        val before = db.transactions().count().first()
        val first = repo.syncSms(listOf(old, spend, reminder), now)
        assertEquals(1, first.added)
        assertEquals(before + 1, db.transactions().count().first())

        val again = repo.syncSms(listOf(old, spend, reminder), now)
        assertEquals(0, again.added + again.duplicates + again.notUnderstood)
        assertEquals(before + 1, db.transactions().count().first())
    }

    /** #109 (0.14.0): a name Don typed for a spend goes on later SMS from the same shop. Made-up data. */
    @Test
    fun aTypedNameIsLearnedForLaterSms() = runBlocking {
        val repo = (context as FinanceApp).repository
        val db = repo.database()
        val base = 1_700_000_000_000L
        db.transactions().insertAll(listOf(imported(base, 77, "Corner tea stall", "Food", null).copy(origin = ORIGIN_MANUAL, fromSms = false)))
        repo.syncSms(listOf(SmsMessage(951, "VM-HDFCBK-S", "Spent Rs.77.00 On HDFC Bank Card 1234 At TEASTALL9 On 2026-11-01", base + minute)))
        repo.syncSms(listOf(SmsMessage(952, "VM-HDFCBK-S", "Spent Rs.88.00 On HDFC Bank Card 1234 At TEASTALL9 On 2026-11-02", base + 1_440 * minute)))
        val later = db.transactions().search("Corner tea stall", fromMillis = null, toMillis = null, last4 = null, category = null, minPaise = null, maxPaise = null, limit = 10).first()
        assertTrue("the second SMS carries the typed name", later.any { it.amountPaise == 8_800L && it.origin == "sms" })
    }

    private fun smsEntry(time: Long, paise: Long, kind: String, merchant: String?) = TransactionEntity(
        sourceRow = 0, timeMillis = time, amountPaise = paise, currency = "INR", kind = kind, rawType = "SMS",
        bank = "HDFC Bank", accountLast4 = "7777", merchant = merchant, note = null, category = null, referenceNo = null,
        fromSms = true, origin = "sms",
    )

    /**
     * 1.1.1 (R1, R3): two real spends of the same amount minutes apart are both kept, the same SMS text sent
     * twice is still one, and a dollar spend waits for its rupee value instead of being saved as the card limit.
     */
    @Test
    fun equalSpendsAreBothKeptAndAForeignSpendWaits() = runBlocking {
        val repo = (context as FinanceApp).repository
        val db = repo.database()
        val base = 1_766_000_000_000L
        val first = "Rs 480.00 spent on HDFC Bank Card XX7777 at DEMOFOOD on 30-12-26 12:01."
        val msgs = listOf(
            SmsMessage(101, "VM-HDFCBK", first, base),
            SmsMessage(102, "VM-HDFCBK", "Rs 480.00 spent on HDFC Bank Card XX7777 at DEMOFOOD on 30-12-26 12:04.", base + 3 * minute),
            SmsMessage(103, "VM-HDFCBK", first, base + 4 * minute),
            SmsMessage(104, "VM-HDFCBK", "USD 20.00 spent on HDFC Bank Card XX7777 at DEMOSHOP on 30-12-26. Avl Lmt: INR 1,45,400.00", base + 10 * minute),
        )
        val r = repo.syncSms(msgs)
        assertEquals(3, r.added)
        assertEquals(1, r.duplicates)
        val all = db.transactions().since(base - minute)
        assertEquals(2, all.count { it.amountPaise == 48_000L && it.kind == "EXPENSE" })
        val foreign = all.single { it.currency == "USD" }
        assertEquals("OTHER", foreign.kind)
        assertEquals(2_000L, foreign.amountPaise)
        assertTrue("no entry holds the card limit", all.none { it.amountPaise == 14_540_000L })
        assertTrue(repo.questions().any { it.kind == com.inbakumar.finance.core.questions.QuestionKind.FOREIGN && it.entryId == foreign.id })
    }

    /**
     * 1.1.1 (R6): entries an SMS saved wrongly before 1.1.1 are put right from that same SMS, an entry Don
     * touched is left alone, and one undo puts them all back.
     */
    @Test
    fun savedEntriesAreFixedFromTheirSmsAndCanBeUndone() = runBlocking {
        val repo = (context as FinanceApp).repository
        val db = repo.database()
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        val dollar = SmsMessage(201, "VM-HDFCBK", "USD 20.00 spent on HDFC Bank Card XX7777 at DEMOSHOP on 20-12-26. Avl Lmt: INR 1,45,400.00", now - 10 * day)
        val refund = SmsMessage(202, "VM-SBICRD", "Refund of Rs 1,299.00 has been credited to your SBI Credit Card ending 3333 on 21-12-26.", now - 9 * day)
        val sip = SmsMessage(203, "VM-HDFCBK", "Rs 5,000.00 debited from A/c XX4444 on 05-12-26 towards SIP.", now - 8 * day)
        val sip2 = SmsMessage(204, "VM-HDFCBK", "Rs 6,000.00 debited from A/c XX4444 on 06-12-26 towards SIP.", now - 7 * day)
        val ids = db.transactions().insertAll(
            listOf(
                smsEntry(dollar.timeMillis, 14_540_000, "EXPENSE", "Demoshop"),
                smsEntry(refund.timeMillis, 129_900, "CARD_PAYMENT", null),
                smsEntry(sip.timeMillis, 500_000, "EXPENSE", null),
                smsEntry(sip2.timeMillis, 600_000, "EXPENSE", null).copy(excluded = true),
            ),
        )
        db.sms().insert(listOf(dollar, refund, sip, sip2).mapIndexed { i, m -> SmsSeenEntity(m.id, m.timeMillis, "HDFC Bank", "ADDED", ids[i], null) })

        repo.syncSms(listOf(dollar, refund, sip, sip2), now)

        val a = db.transactions().get(ids[0])!!
        assertEquals("USD", a.currency)
        assertEquals(2_000L, a.amountPaise)
        assertEquals("OTHER", a.kind)
        assertEquals("REFUND", db.transactions().get(ids[1])!!.kind)
        assertEquals("INVESTED", db.transactions().get(ids[2])!!.kind)
        assertEquals("one Don touched is left alone", "EXPENSE", db.transactions().get(ids[3])!!.kind)
        assertEquals(3, repo.moneyFixes()!!.fixes.size)

        assertEquals(3, repo.undoMoneyFixes())
        val back = db.transactions().get(ids[0])!!
        assertEquals("INR", back.currency)
        assertEquals(14_540_000L, back.amountPaise)
        assertEquals("EXPENSE", back.kind)
        assertEquals("CARD_PAYMENT", db.transactions().get(ids[1])!!.kind)
        assertEquals("EXPENSE", db.transactions().get(ids[2])!!.kind)
        assertTrue(repo.moneyFixes()!!.undone)
    }
}

