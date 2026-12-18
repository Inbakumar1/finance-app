package com.inbakumar.finance.app.budget

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inbakumar.finance.app.FinanceApp
import java.util.concurrent.TimeUnit

/** Checks budgets twice a day so alerts arrive even when the app stays closed. Runs on the phone only. */
class BudgetCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        return runCatching { BudgetNotifier.post(app, app.repository.newBudgetAlerts()) }
            .fold(onSuccess = { Result.success() }, onFailure = { Result.retry() })
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "budget-check",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BudgetCheckWorker>(12, TimeUnit.HOURS).build(),
            )
        }
    }
}
