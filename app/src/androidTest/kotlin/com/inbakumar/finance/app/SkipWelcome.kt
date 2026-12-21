package com.inbakumar.finance.app

import androidx.test.platform.app.InstrumentationRegistry
import com.inbakumar.finance.app.settings.AppSettings
import org.junit.rules.ExternalResource

/** Marks the on-phone welcome (#101) as done before the app opens, for tests about other screens. */
class SkipWelcome : ExternalResource() {
    override fun before() {
        AppSettings(InstrumentationRegistry.getInstrumentation().targetContext).welcomeDone = true
    }
}
