package com.inbakumar.finance.app.settings

import android.content.Context
import android.net.Uri

/**
 * Small choices kept on the phone (not in the encrypted database, since they hold no money data):
 * screenshots on or off, the folder shared with Ilakya, and which SMS rules last ran.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("aagaaru_settings", Context.MODE_PRIVATE)

    /** On by default while Don tests, so he can share screens. Off hides the app from screenshots and recent apps. */
    var allowScreenshots: Boolean
        get() = prefs.getBoolean(KEY_SCREENSHOTS, true)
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

    companion object {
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
