package com.inbakumar.finance.app

import android.app.Application
import com.inbakumar.finance.app.budget.BudgetCheckWorker
import com.inbakumar.finance.app.data.FinanceRepository
import com.inbakumar.finance.app.lock.LockState

class FinanceApp : Application() {
    val repository: FinanceRepository by lazy { FinanceRepository(this) }
    val lock = LockState()

    override fun onCreate() {
        super.onCreate()
        BudgetCheckWorker.schedule(this)
    }
}
