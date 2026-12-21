package com.inbakumar.finance.app.settings

import android.content.Context
import android.net.Uri

/**
 * Small choices kept on the phone (not in the encrypted database, since they hold no money data):
 * screenshots on or off, the folder shared with Ilakya, and which SMS rules last ran.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("aagaaru_settings", Context.MODE_PRIVATE)

    /**
     * Off by default from 0.7.0, so recent apps never show Don's figures (FLAG_SECURE). He turns it
     * on in Settings > Privacy when he wants to share a screen.
     */
    var allowScreenshots: Boolean
        get() = prefs.getBoolean(KEY_SCREENSHOTS, false)
        set(value) { prefs.edit().putBoolean(KEY_SCREENSHOTS, value).apply() }

    /** The folder Don picked for Ilakya (a Google Drive folder), or null when sharing is off. */
    var ilakyaFolder: Uri?
        get() = prefs.getString(KEY_FOLDER, null)?.let(Uri::parse)
        set(value) { prefs.edit().putString(KEY_FOLDER, value?.toString()).apply() }

    var lastSharedMillis: Long
        get() = prefs.getLong(KEY_SHARED_AT, 0)
        set(value) { prefs.edit().putLong(KEY_SHARED_AT, value).apply() }

    /** The SMS rules version that last read the inbox; older means "Not understood" SMS get another read. */
    var smsRulesVersion: Int
        get() = prefs.getInt(KEY_SMS_RULES, 1)
        set(value) { prefs.edit().putInt(KEY_SMS_RULES, value).apply() }

    /** Shows ₹ •••• in place of every amount, for showing the app to someone. */
    var hideAmounts: Boolean
        get() = prefs.getBoolean(KEY_HIDE, false)
        set(value) { prefs.edit().putBoolean(KEY_HIDE, value).apply() }

    /** "system", "light" or "dark". */
    var theme: String
        get() = prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) { prefs.edit().putString(KEY_THEME, value).apply() }

    /** Dims transfers, card payments and other entries that are neither spend nor money in. */
    var fadeNonSpend: Boolean
        get() = prefs.getBoolean(KEY_FADE, false)
        set(value) { prefs.edit().putBoolean(KEY_FADE, value).apply() }

    /** Fingerprint or phone PIN on opening. On unless Don turns it off. */
    var appLockOn: Boolean
        get() = prefs.getBoolean(KEY_LOCK, true)
        set(value) { prefs.edit().putBoolean(KEY_LOCK, value).apply() }

    /** The folder Don picked for backups, or null. */
    var backupFolder: Uri?
        get() = prefs.getString(KEY_BACKUP_FOLDER, null)?.let(Uri::parse)
        set(value) { prefs.edit().putString(KEY_BACKUP_FOLDER, value?.toString()).apply() }

    var lastBackupMillis: Long
        get() = prefs.getLong(KEY_BACKUP_AT, 0)
        set(value) { prefs.edit().putLong(KEY_BACKUP_AT, value).apply() }

    var lastBackupBytes: Long
        get() = prefs.getLong(KEY_BACKUP_SIZE, 0)
        set(value) { prefs.edit().putLong(KEY_BACKUP_SIZE, value).apply() }

    /** Day the spending month starts on, 1 to 28 (salary day). */
    var monthStartDay: Int
        get() = prefs.getInt(KEY_MONTH_START, 1).coerceIn(1, 28)
        set(value) { prefs.edit().putInt(KEY_MONTH_START, value.coerceIn(1, 28)).apply() }

    /** Complete months the "average" is taken over: 3, 6 or 12. */
    var averageMonths: Int
        get() = prefs.getInt(KEY_AVERAGE, 6).let { if (it in AVERAGE_CHOICES) it else 6 }
        set(value) { prefs.edit().putInt(KEY_AVERAGE, value).apply() }

    /** Cash taken out at an ATM counts as spending (off: only what the cash is spent on counts, when entered). */
    var cashIsSpend: Boolean
        get() = prefs.getBoolean(KEY_CASH, false)
        set(value) { prefs.edit().putBoolean(KEY_CASH, value).apply() }

    /** Don closed the first-run setup checklist. */
    var setupDismissed: Boolean
        get() = prefs.getBoolean(KEY_SETUP_DONE, false)
        set(value) { prefs.edit().putBoolean(KEY_SETUP_DONE, value).apply() }

    /** When sharing with Ilakya last failed, or 0; cleared by the next share that works. For the health banner. */
    var ilakyaFailedMillis: Long
        get() = prefs.getLong(KEY_ILAKYA_FAILED, 0)
        set(value) { prefs.edit().putLong(KEY_ILAKYA_FAILED, value).apply() }

    /** When the last bank SMS read ran, for the health banner. */
    var lastSmsReadMillis: Long
        get() = prefs.getLong(KEY_SMS_READ_AT, 0)
        set(value) { prefs.edit().putLong(KEY_SMS_READ_AT, value).apply() }

    /** Puts the counting choices where every query reads them. */
    fun applyPeriod() {
        com.inbakumar.finance.app.data.Period.startDay = monthStartDay
        com.inbakumar.finance.app.data.Period.averageMonths = averageMonths
        com.inbakumar.finance.app.data.Period.cashIsSpend = cashIsSpend
    }

    /** My AI (#85, #94): off by default; when on, "Ask my AI" can send a read-only summary. */
    var myAiOn: Boolean
        get() = prefs.getBoolean(KEY_MY_AI, false)
        set(value) { prefs.edit().putBoolean(KEY_MY_AI, value).apply() }

    /** Which assistant "Ask my AI" opens: "chatgpt", "claude" or "other" (any app, through the share list). */
    var myAiApp: String
        get() = prefs.getString(KEY_MY_AI_APP, AI_CHATGPT) ?: AI_CHATGPT
        set(value) { prefs.edit().putString(KEY_MY_AI_APP, value).apply() }

    /** Automation actions (#86): off by default; when on, another app can open a filled-in Add spend. */
    var automationOn: Boolean
        get() = prefs.getBoolean(KEY_AUTOMATION, false)
        set(value) { prefs.edit().putBoolean(KEY_AUTOMATION, value).apply() }

    /** The first-run introduction (A7) has been seen. */
    var firstRunDone: Boolean
        get() = prefs.getBoolean(KEY_FIRST_RUN, false)
        set(value) { prefs.edit().putBoolean(KEY_FIRST_RUN, value).apply() }

    companion object {
        const val KEY_MY_AI = "my_ai_on"
        const val KEY_MY_AI_APP = "my_ai_app"
        const val KEY_AUTOMATION = "automation_on"
        const val KEY_FIRST_RUN = "first_run_done"
        const val AI_CHATGPT = "chatgpt"
        const val AI_CLAUDE = "claude"
        const val AI_OTHER = "other"
        val AVERAGE_CHOICES = listOf(3, 6, 12)
        private const val KEY_MONTH_START = "month_start_day"
        private const val KEY_AVERAGE = "average_months"
        private const val KEY_CASH = "cash_is_spend"
        private const val KEY_SETUP_DONE = "setup_dismissed"
        private const val KEY_ILAKYA_FAILED = "ilakya_failed_at"
        private const val KEY_SMS_READ_AT = "sms_read_at"
        private const val KEY_BACKUP_FOLDER = "backup_folder"
        private const val KEY_BACKUP_AT = "backup_at"
        private const val KEY_BACKUP_SIZE = "backup_size"
        const val THEME_SYSTEM = "system"
        const val THEME_LIGHT = "light"
        const val THEME_DARK = "dark"
        private const val KEY_HIDE = "hide_amounts"
        private const val KEY_THEME = "theme"
        private const val KEY_FADE = "fade_non_spend"
        private const val KEY_LOCK = "app_lock"
        private const val KEY_SCREENSHOTS = "allow_screenshots"
        private const val KEY_FOLDER = "ilakya_folder"
        private const val KEY_SHARED_AT = "ilakya_shared_at"
        private const val KEY_SMS_RULES = "sms_rules_version"
    }
}
