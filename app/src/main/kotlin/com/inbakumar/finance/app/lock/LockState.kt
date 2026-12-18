package com.inbakumar.finance.app.lock

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** When the app locks. Pure logic so it can be tested without a phone. */
object LockPolicy {
    /** Leaving the app for longer than this locks it again. */
    const val TIMEOUT_MS: Long = 60_000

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

    fun onUnlocked() { unlocked = true }

    fun onLeft(nowMillis: Long) { if (unlocked) leftAtMillis = nowMillis }

    fun onReturned(nowMillis: Long) {
        val left = leftAtMillis ?: return
        leftAtMillis = null
        if (unlocked && LockPolicy.shouldLock(left, nowMillis)) unlocked = false
    }
}
