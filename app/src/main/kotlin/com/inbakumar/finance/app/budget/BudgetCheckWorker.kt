package com.inbakumar.finance.app.budget

import android.content.Context
import androidx.work.CoroutineWorker
import kotlinx.coroutines.CancellationException
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.bills.BillNotifier
import java.util.concurrent.TimeUnit

/**
 * Checks budgets and bills twice a day so alerts arrive even when the app stays closed. Runs on
 * the phone only. Because it runs every 12 hours, a reminder can arrive up to 12 hours after its day starts.
 */
class BudgetCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        return runCatching {
            // A missed SMS wake-up is caught here at the latest.
            if (com.inbakumar.finance.app.sms.SmsInbox.canRead(app)) {
                app.repository.syncSms(com.inbakumar.finance.app.sms.SmsInbox.read(app, app.repository.smsReadFrom()))
            }
            BudgetNotifier.post(app, app.repository.newBudgetAlerts())
            BillNotifier.post(app, app.repository.newBillReminders(), app.repository.zone)
        }
            .fold(onSuccess = { Result.success() }, onFailure = { if (it is CancellationException) throw it else Result.retry() })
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
