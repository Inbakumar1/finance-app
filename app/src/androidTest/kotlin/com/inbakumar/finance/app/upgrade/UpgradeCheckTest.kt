package com.inbakumar.finance.app.upgrade

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.data.PayeeRuleEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/*
 * Run by CI's upgrade check only, never in the normal device tests: 0.7.0 (the build Don has) wrote
 * made-up data with its own test, then the 0.8.0 release build was installed over it and opened.
 * This checks, as 0.8.0, that every row Don would care about is still there. Made-up data only.
 * The numbers match BackupStep1WriteTest in 0.7.0.
 */
@RunWith(AndroidJUnit4::class)
class UpgradeCheckTest {
    @Test
    fun dataFrom070IsKeptAfterUpgrade() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FinanceApp>()
        val db = app.repository.database()
        assertEquals("transactions written by 0.7.0", 250, db.transactions().count().first())
        assertEquals(8_000_00L, db.budgets().allNow().single().monthlyPaise)
        assertEquals(60_000_00L, db.budgets().monthlyChanges().first().single().amountPaise)
        assertEquals("Edited shop", db.edits().find("key")?.merchant)
        // Version 9's new tables work on the upgraded database.
        db.rules().upsertPayeeRule(PayeeRuleEntity("sample shop 1", "Sample shop 1", 1))
        assertTrue(db.rules().payeeRulesNow().any { it.payeeKey == "sample shop 1" })
        db.rules().deletePayeeRule("sample shop 1")
    }
}
