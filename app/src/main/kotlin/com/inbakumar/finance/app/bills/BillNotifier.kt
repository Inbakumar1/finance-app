package com.inbakumar.finance.app.bills

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.inbakumar.finance.app.MainActivity
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.budget.BudgetNotifier
import com.inbakumar.finance.app.data.BillDue
import com.inbakumar.finance.core.model.Money
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Posts bill reminders. On the lock screen only "Bill reminder" shows; the bill's name and amount
 * appear once the phone is unlocked. The app never pays: Don pays in his bank or card app.
 */
object BillNotifier {
    private const val CHANNEL = "bills"
    private val date = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

    fun post(context: Context, due: List<BillDue>, zone: ZoneId) {
        if (due.isEmpty() || !BudgetNotifier.canNotify(context)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Bill reminders", NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val publicVersion = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_budget)
            .setContentTitle("Bill reminder")
            .build()
        val today = LocalDate.now(zone)
        due.forEach { b ->
            val dueDate = LocalDate.ofEpochDay(b.dueEpochDay)
            val title = "${b.name} ${whenText(today, dueDate)}"
            val amount = b.amountPaise?.let { "Last bill ${Money.format(it)}. " }.orEmpty()
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_budget)
                .setContentTitle(title)
                .setContentText("${amount}Mark it paid in the app once you've paid.")
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setPublicVersion(publicVersion)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            try {
                NotificationManagerCompat.from(context).notify(("bill-" + b.billId).hashCode(), notification)
            } catch (e: SecurityException) {
                // Permission was withdrawn between the check and the post; the Bills screen still shows it.
            }
        }
    }

    fun whenText(today: LocalDate, due: LocalDate): String {
        val days = ChronoUnit.DAYS.between(today, due)
        return when {
            days < 0 -> "was due ${date.format(due)}"
            days == 0L -> "is due today"
            days == 1L -> "is due tomorrow"
            else -> "is due in $days days (${date.format(due)})"
        }
    }
}
