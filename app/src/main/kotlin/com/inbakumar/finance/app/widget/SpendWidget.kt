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

        /** The widget's figures, sealed with the Keystore key (audit E13) rather than kept as plain settings. */
        private fun file(context: Context) = java.io.File(context.noBackupFilesDir, "widget.bin")

        /** Saves the latest figures and redraws any widgets on the Home screen. */
        fun save(context: Context, spendPaise: Long, line: String, bills: String) {
            // Figures from before 0.10.0 sat in plain settings; they are removed.
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            val json = org.json.JSONObject().put("spend", spendPaise).put("line", line).put("bills", bills)
            runCatching { com.inbakumar.finance.app.data.SealedText.write(file(context), json.toString()) }
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, SpendWidget::class.java)) }.getOrNull() ?: return
            if (ids.isNotEmpty()) ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        /** Redraws the widgets with the saved figures, after a privacy setting changed. */
        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, SpendWidget::class.java)) }.getOrNull() ?: return
            ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val saved = runCatching {
                com.inbakumar.finance.app.data.SealedText.read(file(context))?.let { org.json.JSONObject(it) }
            }.getOrNull()
            // X5: with the app lock on, the widget hides amounts too, unless Don chose to show them there.
            val hidden = AppSettings(context).let { it.hideAmounts || (it.appLockOn && !it.widgetShowsAmounts) }
            val v = RemoteViews(context.packageName, R.layout.widget_spend)
            if (saved != null) {
                val spend = Money.format(Money.roundToRupee(saved.optLong("spend", 0))).removeSuffix(".00")
                v.setTextViewText(R.id.widget_spend, if (hidden) "₹ ••••" else spend)
                v.setTextViewText(R.id.widget_line, if (hidden) context.getString(R.string.widget_hidden) else saved.optString("line", ""))
                v.setTextViewText(R.id.widget_bills, saved.optString("bills", ""))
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
