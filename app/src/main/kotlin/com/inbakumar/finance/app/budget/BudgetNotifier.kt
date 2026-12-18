package com.inbakumar.finance.app.budget

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.inbakumar.finance.app.MainActivity
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.data.BudgetAlert
import com.inbakumar.finance.core.model.Money

/**
 * Posts budget alerts. On the lock screen only "Budget alert" shows; the category and amounts
 * appear once the phone is unlocked.
 */
object BudgetNotifier {
    private const val CHANNEL = "budgets"

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun post(context: Context, alerts: List<BudgetAlert>) {
        if (alerts.isEmpty() || !canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Budget alerts", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_budget)
            .setContentTitle("Budget alert")
            .build()
        // Only the highest step per category, so 70 and 90 don't both arrive at once.
        alerts.groupBy { it.category }.values.map { it.maxBy { a -> a.level } }.forEach { a ->
            val title = if (a.level >= 100) "${a.category}: budget used up" else "${a.category}: ${a.level}% of budget used"
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_budget)
                .setContentTitle(title)
                .setContentText("${Money.format(a.spentPaise)} of ${Money.format(a.budgetPaise)} this month")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(a.category.hashCode(), notification)
            } catch (e: SecurityException) {
                // Permission was withdrawn between the check and the post; the app screen still shows it.
            }
        }
    }
}
