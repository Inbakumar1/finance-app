package com.inbakumar.finance.app.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** When the app locks. Pure logic so it can be tested without a phone. */
object LockPolicy {
    /** Leaving the app for longer than this locks it again. */
    const val TIMEOUT_MS: Long = 60_000

    /** Longest time in the file picker before the app locks anyway. */
    const val PICKER_TIMEOUT_MS: Long = 10 * 60_000

    fun shouldLock(leftAtMillis: Long, nowMillis: Long, timeoutMs: Long = TIMEOUT_MS): Boolean =
        nowMillis - leftAtMillis >= timeoutMs || nowMillis < leftAtMillis
}

/**
 * Lives as long as the app process. A fresh start is always locked; so is a return after
 * [LockPolicy.TIMEOUT_MS] away. The clock going backwards also locks, to be safe.
 */
class LockState {
    var unlocked by mutableStateOf(false)
        private set
    private var leftAtMillis: Long? = null
    private var pickingSinceMillis: Long? = null

    fun onUnlocked() { unlocked = true }

    /**
     * Don is choosing a file in the system picker, which he opened from inside the app.
     * Finding a backup in Google Drive can take minutes, so this does not count as leaving,
     * up to [LockPolicy.PICKER_TIMEOUT_MS].
     */
    fun onPickerOpened(nowMillis: Long) { if (unlocked) pickingSinceMillis = nowMillis }

    fun onPickerClosed() { pickingSinceMillis = null }

    fun onLeft(nowMillis: Long) { if (unlocked && pickingSinceMillis == null) leftAtMillis = nowMillis }

    fun onReturned(nowMillis: Long) {
        pickingSinceMillis?.let { since ->
            if (LockPolicy.shouldLock(since, nowMillis, LockPolicy.PICKER_TIMEOUT_MS)) {
                pickingSinceMillis = null
                unlocked = false
            }
            return
        }
        val left = leftAtMillis ?: return
        leftAtMillis = null
        if (unlocked && LockPolicy.shouldLock(left, nowMillis)) unlocked = false
    }
}
