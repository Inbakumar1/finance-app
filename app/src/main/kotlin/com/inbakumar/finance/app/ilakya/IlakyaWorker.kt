package com.inbakumar.finance.app.ilakya

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.settings.AppSettings
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Once a day, around 4:15 AM, reads Ilakya's bank email file and writes the daily summary into
 * the folder Don picked, ahead of Ilakya's morning report. Does nothing until a folder is picked.
 * Android may run it later than planned to save battery.
 */
class IlakyaWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        val folder = AppSettings(app).ilakyaFolder ?: return Result.success()
        // N21: the second, later run only reads the email file the 4:42 AM feed has written.
        if (inputData.getBoolean(EMAILS_ONLY, false)) {
            return runCatching { app.repository.readEmailFile(folder) }.fold(
                onSuccess = { Result.success() },
                onFailure = {
                    if (it is CancellationException) throw it
                    app.crashLog.record("Email file read stopped", it)
                    Result.retry()
                },
            )
        }
        return runCatching { app.repository.shareWithIlakya(folder) }.fold(
            onSuccess = { AppSettings(app).ilakyaFailedMillis = 0; Result.success() },
            onFailure = {
                if (it is CancellationException) throw it
                AppSettings(app).ilakyaFailedMillis = System.currentTimeMillis()
                app.crashLog.record("Ilakya share stopped", it)
                Result.retry()
            },
        )
    }

    companion object {
        private const val EMAILS_ONLY = "emails_only"

        fun schedule(context: Context) {
            scheduleEmailRead(context)
            val now = ZonedDateTime.now(java.time.ZoneId.of("Asia/Kolkata"))
            var next = now.with(LocalTime.of(4, 15))
            if (!next.isAfter(now)) next = next.plusDays(1)
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "ilakya-daily",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<IlakyaWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                    .build(),
            )
        }

        /**
         * N21: the email feed writes its file at 4:42 AM, after the 4:15 AM run, so a second run
         * around 6:30 AM reads the new file the same morning.
         */
        private fun scheduleEmailRead(context: Context) {
            val now = ZonedDateTime.now(java.time.ZoneId.of("Asia/Kolkata"))
            var next = now.with(LocalTime.of(6, 30))
            if (!next.isAfter(now)) next = next.plusDays(1)
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "email-read-daily",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<IlakyaWorker>(24, TimeUnit.HOURS)
                    .setInitialDelay(Duration.between(now, next).toMinutes(), TimeUnit.MINUTES)
                    .setInputData(androidx.work.workDataOf(EMAILS_ONLY to true))
                    .build(),
            )
        }
    }
}
