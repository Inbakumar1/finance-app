package com.inbakumar.finance.app

import android.app.Application
import com.inbakumar.finance.app.budget.BudgetCheckWorker
import com.inbakumar.finance.app.data.FinanceRepository
import com.inbakumar.finance.app.diag.CrashLog
import com.inbakumar.finance.app.lock.LockState

class FinanceApp : Application() {
    val repository: FinanceRepository by lazy { FinanceRepository(this) }
    val lock = LockState()
    val crashLog: CrashLog by lazy { CrashLog(this) }

    override fun onCreate() {
        super.onCreate()
        crashLog.install()
        com.inbakumar.finance.app.settings.AppSettings(this).applyPeriod()
        BudgetCheckWorker.schedule(this)
        com.inbakumar.finance.app.ilakya.IlakyaWorker.schedule(this)
        com.inbakumar.finance.app.datasafety.BackupWorker.schedule(this)
    }
}
