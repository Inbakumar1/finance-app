package com.inbakumar.finance.core.importer

import java.time.LocalDate
import java.time.LocalTime

/**
 * 1.3.0: one payment read from a statement or a screenshot, before it is checked against what
 * Aagaaru already has. [time] is null when only the day is known; [timeGuessed] marks a time worked
 * out from words like "2 hours ago", which is near but not exact.
 */
data class Found(
    val date: LocalDate,
    val time: LocalTime?,
    val amountPaise: Long,
    val moneyIn: Boolean,
    val name: String?,
    /** The UPI reference (UTR), when the source shows one. */
    val ref: String?,
    /** The last digits of the account or card it was paid from or into, when shown. */
    val last4: String?,
    /** True when it was paid by a card (a card on UPI), not from a bank account. */
    val card: Boolean = false,
    /** Where it came from in its file: the row, or the order on the screenshot, for messages. */
    val line: Int = 0,
    val timeGuessed: Boolean = false,
    /**
     * 1.3.1 (I7): true when a screenshot's amount had no rupee sign the phone could read, so the
     * figure may be off (the sign is sometimes read as the digit 2). Such rows wait unticked.
     */
    val amountDoubt: Boolean = false,
) {
    val exact: Boolean get() = time != null && !timeGuessed
}
