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

    private companion object {
        const val KEY_SCREENSHOTS = "allow_screenshots"
        const val KEY_FOLDER = "ilakya_folder"
        const val KEY_SHARED_AT = "ilakya_shared_at"
        const val KEY_SMS_RULES = "sms_rules_version"
    }
}
