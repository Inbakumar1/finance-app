package com.inbakumar.finance.app.lock

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LockStateTest {
    @Test fun freshStartIsLocked() = assertFalse(LockState().unlocked)

    @Test fun shortTripAwayStaysUnlocked() {
        val s = LockState().apply { onUnlocked(); onLeft(1_000); onReturned(1_000 + 59_000) }
        assertTrue(s.unlocked)
    }

    @Test fun oneMinuteAwayLocks() {
        val s = LockState().apply { onUnlocked(); onLeft(1_000); onReturned(1_000 + 60_000) }
        assertFalse(s.unlocked)
    }

    @Test fun clockGoingBackwardsLocks() {
        val s = LockState().apply { onUnlocked(); onLeft(100_000); onReturned(50_000) }
        assertFalse(s.unlocked)
    }

    @Test fun returnWithoutLeavingStaysUnlocked() {
        val s = LockState().apply { onUnlocked(); onReturned(5_000) }
        assertTrue(s.unlocked)
    }

    @Test fun aLongTimeInTheFilePickerDoesNotLock() {
        val s = LockState().apply {
            onUnlocked(); onPickerOpened(1_000); onLeft(1_000); onReturned(1_000 + 5 * 60_000); onPickerClosed()
        }
        assertTrue(s.unlocked)
    }

    @Test fun theFilePickerStillLocksAfterTenMinutes() {
        val s = LockState().apply {
            onUnlocked(); onPickerOpened(1_000); onLeft(1_000); onReturned(1_000 + 10 * 60_000); onPickerClosed()
        }
        assertFalse(s.unlocked)
    }

    @Test fun leavingAfterThePickerClosedLocksAsUsual() {
        val s = LockState().apply {
            onUnlocked(); onPickerOpened(1_000); onLeft(1_000); onReturned(2_000); onPickerClosed()
            onLeft(3_000); onReturned(3_000 + 60_000)
        }
        assertFalse(s.unlocked)
    }
}
