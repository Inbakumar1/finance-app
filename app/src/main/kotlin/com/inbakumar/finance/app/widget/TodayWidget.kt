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

/**
 * 1.4.0: the "Today" Home screen widget: what is safe to spend today, what needs Don, and the card
 * to use at a shop. Like the spend widget it shows saved figures, sealed on the phone, and hides
 * amounts the same way.
 */
class TodayWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, views(context)) }
    }

    companion object {
        private fun file(context: Context) = java.io.File(context.noBackupFilesDir, "widget-today.bin")

        fun save(context: Context, safe: String, needs: String, card: String) {
            val json = org.json.JSONObject().put("safe", safe).put("needs", needs).put("card", card)
            runCatching { com.inbakumar.finance.app.data.SealedText.write(file(context), json.toString()) }
            redraw(context)
        }

        fun redraw(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, TodayWidget::class.java)) }.getOrNull() ?: return
            ids.forEach { manager.updateAppWidget(it, views(context)) }
        }

        private fun views(context: Context): RemoteViews {
            val saved = runCatching { com.inbakumar.finance.app.data.SealedText.read(file(context))?.let { org.json.JSONObject(it) } }.getOrNull()
            val hidden = AppSettings(context).let { it.hideAmounts || (it.appLockOn && !it.widgetShowsAmounts) }
            val v = RemoteViews(context.packageName, R.layout.widget_today)
            if (saved != null) {
                v.setTextViewText(R.id.today_safe, if (hidden) context.getString(R.string.widget_hidden) else saved.optString("safe"))
                v.setTextViewText(R.id.today_needs, saved.optString("needs"))
                v.setTextViewText(R.id.today_card, saved.optString("card"))
            }
            val open = PendingIntent.getActivity(
                context, 1, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            v.setOnClickPendingIntent(R.id.today_root, open)
            return v
        }
    }
}
