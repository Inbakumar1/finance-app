package com.inbakumar.finance.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.budget.BudgetNotifier
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Reads new bank SMS into transactions, then checks budgets in case one was crossed. */
class SmsSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        if (!SmsInbox.canRead(app)) return Result.success()
        return runCatching {
            val repo = app.repository
            repo.syncSms(SmsInbox.read(app, repo.smsReadFrom()))
            BudgetNotifier.post(app, repo.newBudgetAlerts())
            // F2 (0.15.0): big, doubled or fee charges as a notification, each once.
            com.inbakumar.finance.app.budget.AlertNotifier.post(app, repo.questions())
        }.fold(
            onSuccess = { Result.success() },
            onFailure = {
                if (it is CancellationException) throw it
                app.crashLog.record("SMS read stopped", it)
                Result.retry()
            },
        )
    }

    companion object {
        /** Runs a read a few seconds from now, so a just-arrived SMS is in the inbox first. */
        fun runSoon(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "sms-sync",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<SmsSyncWorker>().setInitialDelay(8, TimeUnit.SECONDS).build(),
            )
        }
    }
}

/**
 * Wakes on each incoming SMS and asks for a read. It does not look at the message itself; the
 * worker reads the inbox, where bank SMS are matched and the rest are skipped.
 */
class SmsArrivedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Telephony.Sms.Intents.SMS_RECEIVED_ACTION) SmsSyncWorker.runSoon(context)
    }
}
