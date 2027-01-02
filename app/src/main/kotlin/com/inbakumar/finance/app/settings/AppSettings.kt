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

    /**
     * When the database had to be set aside because its key couldn't be read (audit E1), or 0.
     * Home asks Don to restore his backup until a restore succeeds or he dismisses it.
     */
    var dbSetAsideMillis: Long
        get() = prefs.getLong("db_set_aside_at", 0)
        // commit, not apply: the app restarts right after this is set (X1), and apply could be lost.
        set(value) { prefs.edit().putLong("db_set_aside_at", value).commit() }

    /** Entries the money-in check (#100) already changed; it never changes one twice, so Don's own edit back stands. */
    var moneyInChecked: Set<Long>
        get() = prefs.getStringSet("money_in_checked", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
        set(value) { prefs.edit().putStringSet("money_in_checked", value.map { it.toString() }.toSet()).apply() }

    /** 0 until the one-time 0.10.0 tidy (shop names, sealed files) has run. */
    var tidyVersion: Int
        get() = prefs.getInt("tidy_version", 0)
        set(value) { prefs.edit().putInt("tidy_version", value).apply() }

    /**
     * #120: senders whose credits Don marked as his own money (changed to Transfer), by shop key.
     * Later credits from them are left out of money in too.
     */
    var ownMoneySenders: Set<String>
        get() = prefs.getStringSet("own_money_senders", emptySet())!!
        set(value) { prefs.edit().putStringSet("own_money_senders", value).apply() }

    /** 1.1 (P14): categories and shops already given a default class once, so Don's later change stands. */
    var classSeeded: Set<String>
        get() = prefs.getStringSet("class_seeded", emptySet())!!
        set(value) { prefs.edit().putStringSet("class_seeded", value).apply() }

    /** #122: how many minus-signed refunds, cashback and credits the 0.13.0 upgrade set right. */
    var minusFixed: Int
        get() = prefs.getInt("minus_fixed", -1)
        set(value) { prefs.edit().putInt("minus_fixed", value).apply() }

    /** 0 until the one-time money-in check over past months has run (0.10.0); 2 from 0.13.0. */
    var moneyInCheckVersion: Int
        get() = prefs.getInt("money_in_check_version", 0)
        set(value) { prefs.edit().putInt("money_in_check_version", value).apply() }

    /** The last read of the email file (N19): when, the file's own time, and what came of it. */
    data class EmailImport(val atMillis: Long, val fileMillis: Long, val matched: Int, val added: Int, val skipped: Int)

    var emailImport: EmailImport?
        get() = prefs.getLong("email_import_at", 0).takeIf { it > 0 }?.let {
            EmailImport(
                it, prefs.getLong("email_import_file", 0), prefs.getInt("email_import_matched", 0),
                prefs.getInt("email_import_added", 0), prefs.getInt("email_import_skipped", 0),
            )
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) {
                    remove("email_import_at")
                } else {
                    putLong("email_import_at", value.atMillis); putLong("email_import_file", value.fileMillis)
                    putInt("email_import_matched", value.matched); putInt("email_import_added", value.added)
                    putInt("email_import_skipped", value.skipped)
                }
            }.apply()
        }

    var lastSharedMillis: Long
        get() = prefs.getLong(KEY_SHARED_AT, 0)
        set(value) { prefs.edit().putLong(KEY_SHARED_AT, value).apply() }

    /** The SMS rules version that last read the inbox; older means "Not understood" SMS get another read. */
    var smsRulesVersion: Int
        get() = prefs.getInt(KEY_SMS_RULES, 1)
        set(value) { prefs.edit().putInt(KEY_SMS_RULES, value).apply() }

    /**
     * What the last read with newer SMS rules brought back from the SMS skipped earlier (#130):
     * when, how many became spends or money, and how many now wait in Not understood. Null before any.
     */
    data class Reread(val atMillis: Long, val added: Int, val toCheck: Int)

    /**
     * F26: seconds Aagaaru was open on screen, per day (last 35 days), so the effort it asks of Don
     * can be seen and brought down. Only time on screen, nothing about what was done.
     */
    fun addScreenTime(day: java.time.LocalDate, seconds: Long) {
        if (seconds <= 0) return
        val map = screenTime().toMutableMap()
        map[day] = (map[day] ?: 0L) + seconds.coerceAtMost(4 * 3_600L)
        val keep = map.filterKeys { it >= day.minusDays(35) }
        prefs.edit().putString("screen_time", keep.entries.joinToString(";") { "${it.key}=${it.value}" }).apply()
    }

    /**
     * T11 (0.16.0): how long the last cold starts took to their first screen, in milliseconds, newest
     * last (up to 10). Measured on Don's phone; time only, nothing else.
     */
    var startups: List<Long>
        get() = prefs.getString("startups", null).orEmpty().split(';').mapNotNull { it.toLongOrNull() }
        set(value) { prefs.edit().putString("startups", value.takeLast(10).joinToString(";")).apply() }

    fun screenTime(): Map<java.time.LocalDate, Long> =
        prefs.getString("screen_time", null).orEmpty().split(';').mapNotNull { part ->
            val (d, s) = part.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            runCatching { java.time.LocalDate.parse(d) to s.toLong() }.getOrNull()
        }.toMap()

    /** G14 (0.15.0): the savings rate Don aims for each month, in percent. */
    var savingsTargetPercent: Int
        get() = prefs.getInt("savings_target", 30)
        set(value) { prefs.edit().putInt("savings_target", value.coerceIn(0, 90)).apply() }

    /**
     * UI3 (0.17.0): the "Retire old app" switch. Off by default: Don's 19 Dec rule keeps totals matching
     * the old app while both run. On, month totals come after refunds (T16) and the comparison with the
     * old app is hidden. The key is the 0.16.0 refunds switch's, so nothing is lost.
     */
    var netOfRefunds: Boolean
        get() = prefs.getBoolean("net_of_refunds", false)
        set(value) { prefs.edit().putBoolean("net_of_refunds", value).apply() }

    /** 1.4.0 (C1): card statement PDFs in the shared folder that wait for Don to type their password. */
    var statementsWaiting: Set<String>
        get() = prefs.getStringSet("statements_waiting", emptySet())!!.toSet()
        set(value) { prefs.edit().putStringSet("statements_waiting", value).apply() }

    /** 1.3.0 (I2): statements in the shared folder already read, by name, size and change time. */
    var folderStatementsSeen: Set<String>
        get() = prefs.getStringSet("folder_statements_seen", emptySet())!!.toSet()
        set(value) { prefs.edit().putStringSet("folder_statements_seen", value).apply() }

    /**
     * P6 (1.2.0): the daily summary carries questions for Don's AI, and its sure answers in the email file
     * are used, each with Undo. Off until Don turns it on, because his morning task has to answer too.
     */
    var aiBridgeOn: Boolean
        get() = prefs.getBoolean("ai_bridge_on", false)
        set(value) { prefs.edit().putBoolean("ai_bridge_on", value).apply() }

    /** S2 (1.1.1): Don answered, once, whether another expense app still runs beside Aagaaru. */
    var oldAppAnswered: Boolean
        get() = prefs.getBoolean("old_app_answered", false) || prefs.contains("net_of_refunds")
        set(value) { prefs.edit().putBoolean("old_app_answered", value).apply() }

    /** G14: below this savings rate the dashboard warns. */
    var savingsWarnPercent: Int
        get() = prefs.getInt("savings_warn", 10)
        set(value) { prefs.edit().putInt("savings_warn", value.coerceIn(-50, 90)).apply() }

    /** F24: when a backup file was last opened and counted (checked), the backup's own date and its size. */
    data class BackupCheck(val atMillis: Long, val backupMadeMillis: Long, val transactions: Int)

    var lastBackupCheck: BackupCheck?
        get() = prefs.getLong("backup_check_at", 0L).takeIf { it > 0 }?.let {
            BackupCheck(it, prefs.getLong("backup_check_made", 0L), prefs.getInt("backup_check_rows", 0))
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove("backup_check_at") else {
                    putLong("backup_check_at", value.atMillis)
                    putLong("backup_check_made", value.backupMadeMillis)
                    putInt("backup_check_rows", value.transactions)
                }
            }.apply()
        }

    var lastReread: Reread?
        get() = prefs.getLong("sms_reread_at", 0L).takeIf { it > 0 }?.let {
            Reread(it, prefs.getInt("sms_reread_added", 0), prefs.getInt("sms_reread_to_check", 0))
        }
        set(value) {
            prefs.edit().apply {
                if (value == null) remove("sms_reread_at") else {
                    putLong("sms_reread_at", value.atMillis)
                    putInt("sms_reread_added", value.added)
                    putInt("sms_reread_to_check", value.toCheck)
                }
            }.apply()
        }

    /** Shows ₹ •••• in place of every amount, for showing the app to someone. */
    var hideAmounts: Boolean
        get() = prefs.getBoolean(KEY_HIDE, false)
        set(value) { prefs.edit().putBoolean(KEY_HIDE, value).apply() }

    /** "system", "light" or "dark". */
    var theme: String
        get() = prefs.getString(KEY_THEME, THEME_SYSTEM) ?: THEME_SYSTEM
        set(value) { prefs.edit().putString(KEY_THEME, value).apply() }

    /** 0.17.0: one of the four colour themes ("emerald", "mist", "forest", "minimal"); Emerald Heritage by default. */
    var palette: String
        get() = prefs.getString("palette", "emerald") ?: "emerald"
        set(value) { prefs.edit().putString("palette", value).apply() }

    /** 0.17.0: Tamil decoration, "subtle" (default) or "minimal". */
    var decoration: String
        get() = prefs.getString("decoration", "subtle") ?: "subtle"
        set(value) { prefs.edit().putString("decoration", value).apply() }

    /** Dims transfers, card payments and other entries that are neither spend nor money in. */
    var fadeNonSpend: Boolean
        get() = prefs.getBoolean(KEY_FADE, false)
        set(value) { prefs.edit().putBoolean(KEY_FADE, value).apply() }

    /** X5: amounts on the Home screen widget while the app lock is on. Off unless Don turns it on. */
    var widgetShowsAmounts: Boolean
        get() = prefs.getBoolean("widget_shows_amounts", false)
        set(value) { prefs.edit().putBoolean("widget_shows_amounts", value).apply() }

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

    /** #110: days early a salary can land and still count in the next month; 0 = off. */
    var salaryEarlyDays: Int
        get() = prefs.getInt("salary_early_days", 0).coerceIn(0, 3)
        set(value) { prefs.edit().putInt("salary_early_days", value.coerceIn(0, 3)).apply() }

    /** Complete months the "average" is taken over: 3, 6 or 12. */
    var averageMonths: Int
        get() = prefs.getInt(KEY_AVERAGE, 6).let { if (it in AVERAGE_CHOICES) it else 6 }
        set(value) { prefs.edit().putInt(KEY_AVERAGE, value).apply() }

    /** Cash taken out at an ATM counts as spending (off: only what the cash is spent on counts, when entered). */
    var cashIsSpend: Boolean
        get() = prefs.getBoolean(KEY_CASH, false)
        set(value) { prefs.edit().putBoolean(KEY_CASH, value).apply() }

    /** The on-phone welcome (#101) was finished or skipped. */
    var welcomeDone: Boolean
        get() = prefs.getBoolean("welcome_done", false)
        set(value) { prefs.edit().putBoolean("welcome_done", value).apply() }

    /** What Aagaaru calls its owner on Home. Kept on this phone only; empty means no name. */
    var ownerName: String
        get() = prefs.getString("owner_name", "") ?: ""
        set(value) { prefs.edit().putString("owner_name", value).apply() }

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
        com.inbakumar.finance.app.data.Period.salaryEarlyDays = salaryEarlyDays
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


    companion object {
        const val KEY_MY_AI = "my_ai_on"
        const val KEY_MY_AI_APP = "my_ai_app"
        const val KEY_AUTOMATION = "automation_on"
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
