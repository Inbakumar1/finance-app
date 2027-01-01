package com.inbakumar.finance.app.budget

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.inbakumar.finance.app.MainActivity
import com.inbakumar.finance.app.R

/**
 * P20, P16 (1.2.0): at most one investment notification a day: a stock that crossed a line in Don's plan,
 * or a monthly investment that didn't go. Advice only; the lock screen shows only "Aagaaru".
 */
object InvestNotifier {
    private const val CHANNEL = "investments"
    private const val PREFS = "invest_notifier"
    private const val KEY_DAY = "last_day"

    fun post(context: Context, todayEpochDay: Long, title: String, text: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_DAY, -1) == todayEpochDay || !BudgetNotifier.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Investments", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_stat_budget).setContentTitle("Aagaaru").build()
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_budget)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(CHANNEL.hashCode(), n)
            prefs.edit().putLong(KEY_DAY, todayEpochDay).apply()
        } catch (e: SecurityException) {
            // Permission withdrawn between the check and the post; the Investments screen still shows it.
        }
    }
}
