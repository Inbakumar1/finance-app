package com.inbakumar.finance.core.bills

import java.time.LocalDate

/**
 * G19 (0.15.0): paid in full and on time? Flags a bill whose last payment came after its due date,
 * one paid only in part once its due date passed, and one with no payment past its due date. A late or
 * short card payment usually brings a late fee or interest on the next statement, so it says to check.
 */
object PaidCheck {
    data class Bill(
        val id: Long,
        val name: String,
        val amountPaise: Long?,
        val nextDue: LocalDate,
        val lastPaidDue: LocalDate?,
        val lastPaidOn: LocalDate?,
    )

    enum class Kind { LATE, SHORT, UNPAID }

    data class Flag(val billId: Long, val name: String, val kind: Kind, val days: Long, val paidPaise: Long = 0)

    /** How long a "paid late" note stays up after the payment. */
    const val LATE_NOTE_DAYS = 45L

    fun flags(bills: List<Bill>, paidSoFar: Map<Long, Long>, today: LocalDate): List<Flag> = bills.flatMap { b ->
        buildList {
            val paidOn = b.lastPaidOn
            val paidDue = b.lastPaidDue
            if (paidOn != null && paidDue != null && paidOn.isAfter(paidDue) && !today.isAfter(paidOn.plusDays(LATE_NOTE_DAYS))) {
                add(Flag(b.id, b.name, Kind.LATE, paidOn.toEpochDay() - paidDue.toEpochDay()))
            }
            if (today.isAfter(b.nextDue)) {
                val paid = paidSoFar[b.id] ?: 0L
                val overdue = today.toEpochDay() - b.nextDue.toEpochDay()
                when {
                    paid > 0 && b.amountPaise != null && paid < b.amountPaise -> add(Flag(b.id, b.name, Kind.SHORT, overdue, paid))
                    paid == 0L -> add(Flag(b.id, b.name, Kind.UNPAID, overdue))
                }
            }
        }
    }
}
