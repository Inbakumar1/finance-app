package com.inbakumar.finance.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.inbakumar.finance.app.MainActivity
import com.inbakumar.finance.app.R
import com.inbakumar.finance.app.settings.AppSettings
import com.inbakumar.finance.core.model.Money

/**
 * The Home screen widget (#41, S34): this month's spend, what is left of the budget, and bills due
 * soon. It shows the figures saved the last time Aagaaru worked them out, and hides them when
 * Settings > Hide amounts is on. A tap opens the app (and its lock, if set).
 */
class SpendWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private const val PREFS = "widget"

        /** Saves the latest figures and redraws any widgets on the Home screen. */
        fun save(context: Context, spendPaise: Long, line: String, bills: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("spend", spendPaise).putString("line", line).putString("bills", bills)
                .putBoolean("ready", true).apply()
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, SpendWidget::class.java)) }.getOrNull() ?: return
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val hidden = AppSettings(context).hideAmounts
            val v = RemoteViews(context.packageName, R.layout.widget_spend)
            if (prefs.getBoolean("ready", false)) {
                val spend = Money.format(Money.roundToRupee(prefs.getLong("spend", 0))).removeSuffix(".00")
                v.setTextViewText(R.id.widget_spend, if (hidden) "₹ ••••" else spend)
                v.setTextViewText(R.id.widget_line, if (hidden) context.getString(R.string.widget_hidden) else prefs.getString("line", ""))
                v.setTextViewText(R.id.widget_bills, prefs.getString("bills", ""))
            }
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.widget_root, open)
            return v
        }
    }
}
