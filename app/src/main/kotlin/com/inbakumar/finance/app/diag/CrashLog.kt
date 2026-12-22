package com.inbakumar.finance.app.diag

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import java.io.File
import java.time.Instant

/**
 * Keeps a short note of why the app closed last time, so Don can copy it to Claude without a
 * computer. It holds only code locations, Android's own exit reason and the phone model:
 * exception messages are cleaned by [clean] so no amounts, names or account numbers are kept.
 * The note stays in the app's private no-backup folder.
 */
class CrashLog(private val context: Context) {
    private val file get() = File(context.noBackupFilesDir, FILE)
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Records any crash on any thread, then lets Android close the app as usual. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record("Crash on thread '${thread.name}'", error) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** Also used for errors the app caught, so a closed screen still leaves a trace. */
    fun record(title: String, error: Throwable) {
        file.writeText(
            buildString {
                appendLine(title)
                appendLine("When: ${Instant.now()}")
                appendLine(deviceLine())
                append(describe(error))
            },
        )
    }

    /**
     * The report to show, or null when the app closed normally last time. Combines our own note
     * with Android's record of how the app last ended (Android 11 and later), which also covers
     * freezes and the phone closing the app, where no Kotlin code runs.
     */
    fun pendingReport(): String? {
        val own = file.takeIf { it.exists() }?.readText()
        val exit = lastUnexpectedExit()
        if (own == null && exit == null) return null
        return buildString {
            appendLine("Aagaaru app report (no amounts, names or account numbers)")
            if (own == null) appendLine(deviceLine())
            exit?.let { appendLine(it) }
            own?.let { append(it) }
        }.trim()
    }

    fun dismiss() {
        file.delete()
        prefs.edit().putLong(KEY_SEEN_EXIT, System.currentTimeMillis()).apply()
    }

    private fun deviceLine() =
        "Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), " +
            "app ${appVersion()}"

    private fun appVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: "?"

    private fun lastUnexpectedExit(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        val am = context.getSystemService(ActivityManager::class.java) ?: return null
        val seen = prefs.getLong(KEY_SEEN_EXIT, 0)
        val info = runCatching { am.getHistoricalProcessExitReasons(context.packageName, 0, 5) }.getOrNull()
            ?.firstOrNull() ?: return null
        if (info.timestamp <= seen || !isUnexpected(info.reason, info.importance)) return null
        return buildString {
            appendLine(
                "Android says the app last ended: ${reasonName(info.reason)}, while it was " +
                    "${if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) "on screen" else "visible"}, " +
                    "at ${Instant.ofEpochMilli(info.timestamp)}",
            )
            info.description?.let { appendLine("Android's note: ${clean(it)}") }
            if (info.reason == ApplicationExitInfo.REASON_ANR) {
                runCatching { info.traceInputStream?.bufferedReader()?.use { mainThreadFrames(it.readText()) } }
                    .getOrNull()?.let { append(it) }
            }
        }.trim()
    }

    companion object {
        private const val FILE = "last-crash.txt"
        private const val PREFS = "diagnostics"
        private const val KEY_SEEN_EXIT = "seen_exit_millis"
        private const val MAX_FRAMES = 30

        /** Exits that were not the user's or the app's own doing, while Don was using the app. */
        fun isUnexpected(reason: Int, importance: Int): Boolean {
            val visible = importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
            val expected = reason in setOf(
                ApplicationExitInfo.REASON_EXIT_SELF,
                ApplicationExitInfo.REASON_USER_REQUESTED,
                ApplicationExitInfo.REASON_USER_STOPPED,
                ApplicationExitInfo.REASON_PACKAGE_UPDATED,
                ApplicationExitInfo.REASON_PERMISSION_CHANGE,
                ApplicationExitInfo.REASON_DEPENDENCY_DIED,
            )
            val alwaysReport = reason in setOf(
                ApplicationExitInfo.REASON_CRASH,
                ApplicationExitInfo.REASON_CRASH_NATIVE,
                ApplicationExitInfo.REASON_ANR,
                ApplicationExitInfo.REASON_INITIALIZATION_FAILURE,
            )
            return alwaysReport || (visible && !expected)
        }

        fun reasonName(reason: Int): String = when (reason) {
            ApplicationExitInfo.REASON_CRASH -> "app crash"
            ApplicationExitInfo.REASON_CRASH_NATIVE -> "native crash"
            ApplicationExitInfo.REASON_ANR -> "app not responding"
            ApplicationExitInfo.REASON_LOW_MEMORY -> "low memory"
            ApplicationExitInfo.REASON_SIGNALED -> "closed by the system (signal)"
            ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "too much battery or CPU"
            ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "failed to start"
            ApplicationExitInfo.REASON_FREEZER -> "frozen by the system"
            ApplicationExitInfo.REASON_OTHER -> "closed by the system (other)"
            else -> "reason $reason"
        }

        /** Exception types and code locations; messages are cleaned. Causes are followed. */
        fun describe(error: Throwable): String = buildString {
            var e: Throwable? = error
            var depth = 0
            val seen = HashSet<Throwable>()
            while (e != null && depth < 5 && seen.add(e)) {
                appendLine((if (depth == 0) "" else "Caused by: ") + e.javaClass.name + (e.message?.let { ": " + clean(it) } ?: ""))
                e.stackTrace.take(MAX_FRAMES).forEach { appendLine("  at $it") }
                e = e.cause
                depth++
            }
        }

        /**
         * Removes anything that could be Don's data from a message: quoted text and long numbers.
         * Short numbers stay because they explain layout errors ("minWidth(-5)").
         */
        fun clean(message: String): String = message
            .replace(Regex("\"[^\"]*\"|'[^']*'|`[^`]*`"), "\"…\"")
            // Second audit Y11: web addresses, email addresses and UPI ids, and numbers written in groups.
            .replace(Regex("(?i)\\b(?:https?|content|file)://\\S+"), "[address]")
            .replace(Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+"), "[address]")
            .replace(Regex("\\d{2,6}(?:[ -]\\d{2,6}){2,}"), "#####")
            .replace(Regex("[0-9][0-9.,]{4,}"), "#####")
            .replace(Regex("\\s+"), " ")
            .take(200)

        /** The main thread's frames from an Android freeze (ANR) trace. */
        fun mainThreadFrames(trace: String): String? {
            val start = trace.indexOf("\"main\"").takeIf { it >= 0 } ?: return null
            return trace.substring(start).lineSequence().drop(1)
                .filter { it.trimStart().startsWith("at ") || it.trimStart().startsWith("native:") || it.trimStart().startsWith("- ") }
                .take(MAX_FRAMES)
                .joinToString("\n", prefix = "Main thread when it froze:\n") { "  " + it.trim() }
        }
    }
}
