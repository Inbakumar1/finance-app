package com.inbakumar.finance.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashLogTest {
    @Test fun cleanRemovesQuotedTextAndLongNumbers() {
        val cleaned = CrashLog.clean("For input string: \"1,23,456.50\" at account 4321000012345678 'SHOP'")
        assertFalse(cleaned, cleaned.contains("456"))
        assertFalse(cleaned, cleaned.contains("12345678"))
        assertFalse(cleaned, cleaned.contains("SHOP"))
    }

    @Test fun cleanKeepsShortNumbersThatExplainLayoutErrors() {
        assertEquals("minWidth(-5) must be >= 0", CrashLog.clean("minWidth(-5) must be >= 0"))
    }

    @Test fun describeFollowsCausesWithCodeLocations() {
        val error = IllegalStateException("outer", IllegalArgumentException("inner \"secret\""))
        val text = CrashLog.describe(error)
        assertTrue(text, text.startsWith("java.lang.IllegalStateException: outer"))
        assertTrue(text, text.contains("Caused by: java.lang.IllegalArgumentException: inner \"…\""))
        assertTrue(text, text.contains("  at com.inbakumar.finance.app.diag.CrashLogTest"))
        assertFalse(text, text.contains("secret"))
    }

    @Test fun mainThreadFramesComeFromTheMainThreadOnly() {
        val trace = """
            "Signal Catcher" daemon prio=10
              at other.Thread.run(Other.java:1)
            "main" prio=5 tid=1 Blocked
              | group="main"
              at com.inbakumar.finance.app.Foo.bar(Foo.kt:12)
              - waiting to lock <0x0>
              at android.os.Looper.loop(Looper.java:288)
        """.trimIndent()
        val frames = CrashLog.mainThreadFrames(trace)!!
        assertTrue(frames, frames.contains("Foo.bar(Foo.kt:12)"))
        assertFalse(frames, frames.contains("Other.java"))
    }

    @Test fun removesAddressesAndGroupedNumbers() {
        // Second audit Y11, made-up values.
        val cleaned = CrashLog.clean("Bad uri content://com.example/doc/12 from someone@example.com card 4111 1111 1111 1111")
        org.junit.Assert.assertFalse(cleaned, cleaned.contains("example"))
        org.junit.Assert.assertFalse(cleaned, cleaned.contains("1111"))
    }
}
