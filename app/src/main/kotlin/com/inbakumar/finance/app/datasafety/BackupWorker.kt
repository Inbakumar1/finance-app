package com.inbakumar.finance.app.datasafety

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.inbakumar.finance.app.FinanceApp
import com.inbakumar.finance.app.settings.AppSettings
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/**
 * Once a week, writes a backup into the folder Don picked, locked with his backup password.
 * Does nothing until both are set. Android may run it later than planned to save battery.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FinanceApp
        val folder = AppSettings(app).backupFolder ?: return Result.success()
        if (BackupFile.password(app) == null) return Result.success()
        return runCatching { app.repository.backupNow(folder) }.fold(
            onSuccess = { Result.success() },
            onFailure = {
                if (it is CancellationException) throw it
                app.crashLog.record("Weekly backup stopped", it)
                Result.retry()
            },
        )
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "aagaaru-weekly-backup",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<BackupWorker>(7, TimeUnit.DAYS).build(),
            )
        }
    }
}
