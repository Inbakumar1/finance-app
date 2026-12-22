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
import com.inbakumar.finance.core.questions.Question
import com.inbakumar.finance.core.questions.QuestionKind

/**
 * F2 (0.15.0): a spend far bigger than usual, a charge that looks doubled, or a bank fee becomes a
 * notification, so a wrong charge is caught in days rather than at the statement. Each question is
 * notified once. On the lock screen only "Aagaaru alert" shows; the details appear once unlocked.
 */
object AlertNotifier {
    private const val CHANNEL = "alerts"
    private const val PREFS = "alert_notifier"
    private const val KEY = "notified"
    val KINDS = setOf(QuestionKind.BIG_SPEND, QuestionKind.DOUBLE_CHARGE, QuestionKind.FEE)

    /** The questions not yet notified, of the alert kinds; marks them notified. */
    fun fresh(context: Context, questions: List<Question>): List<Question> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val done = prefs.getStringSet(KEY, emptySet()).orEmpty()
        val alerts = questions.filter { it.kind in KINDS && it.key !in done }
        if (alerts.isNotEmpty()) prefs.edit().putStringSet(KEY, (done + alerts.map { it.key }).toList().takeLast(500).toSet()).apply()
        return alerts
    }

    fun post(context: Context, questions: List<Question>) {
        val alerts = fresh(context, questions)
        if (alerts.isEmpty() || !BudgetNotifier.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Unusual charges", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_budget)
            .setContentTitle("Aagaaru alert")
            .build()
        val title = if (alerts.size == 1) alerts[0].title else "${alerts.size} charges to look at"
        val text = if (alerts.size == 1) alerts[0].reason else alerts.joinToString(" · ") { it.title }.take(200)
        val notification = NotificationCompat.Builder(context, CHANNEL)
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
            NotificationManagerCompat.from(context).notify(CHANNEL.hashCode(), notification)
        } catch (e: SecurityException) {
            // Permission was withdrawn between the check and the post; Home's Needs you list still shows it.
        }
    }
}
