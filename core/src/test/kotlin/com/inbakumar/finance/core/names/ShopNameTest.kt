package com.inbakumar.finance.core.names

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Made-up shop fields, shaped like the bank wording seen in the app (#97). */
class ShopNameTest {
    @Test fun bankWordingIsCutAway() {
        assertNull(ShopName.clean("by UPI 482086712345"))
        assertNull(ShopName.clean("If not you, call 18001234567"))
        assertNull(ShopName.clean("On 05-12 Not You? Call 18001234567/SMS BLOCK CC 1111 to 9999999999"))
        assertEquals("Demo Cafe", ShopName.clean("DEMO CAFE by UPI 123456789"))
        assertEquals("Demo Mart", ShopName.clean("Demo Mart. If not you, call 1800123456"))
    }

    @Test fun upiHandlesAreNotNames() {
        assertNull(ShopName.clean("*j5m9@pty"))
        assertEquals("*j5m9@pty", ShopName.upiHandle("*j5m9@pty"))
        assertNull(ShopName.upiHandle("Demo Mart"))
    }

    @Test fun capitalNamesGetNormalCase() {
        assertEquals("Amazon Pay India", ShopName.clean("AMAZON PAY INDIA"))
        assertEquals("SBI Life", ShopName.clean("SBI LIFE"))
        assertEquals("Flipkart", ShopName.clean("Flipkart"))
    }

    @Test fun genericWordsAreNotNames() {
        assertNull(ShopName.clean("Uncategorised"))
        assertNull(ShopName.clean("UPI"))
        assertNull(ShopName.clean("  "))
        assertNull(ShopName.clean(null))
    }
}
