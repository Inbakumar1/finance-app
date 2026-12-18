package com.inbakumar.finance.app.data

import com.inbakumar.finance.core.dedupe.DuplicateDetector
import com.inbakumar.finance.core.model.BillReminder
import com.inbakumar.finance.core.model.CategoryDef
import com.inbakumar.finance.core.model.CategoryRule
import com.inbakumar.finance.core.model.Transaction
import com.inbakumar.finance.core.model.TxnKind
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

const val ORIGIN_IMPORT = "import"

/** Kinds that count as spending, stored by name in the database. */
val SPEND_KINDS: List<String> = TxnKind.entries.filter { it.isSpend }.map { it.name }

fun Transaction.toEntity(origin: String): TransactionEntity = TransactionEntity(
    sourceRow = sourceRow,
    timeMillis = time.toEpochMilli(),
    amountPaise = amountPaise,
    currency = currency,
    kind = kind.name,
    rawType = rawType,
    bank = bank,
    // Belt and braces: the importer already masks, but the database must never hold more than 4.
    accountLast4 = accountLast4?.takeLast(4),
    merchant = merchant,
    note = note,
    category = category,
    referenceNo = referenceNo,
    fromSms = fromSms,
    origin = origin,
)

fun TransactionEntity.toModel(): Transaction = Transaction(
    sourceRow = sourceRow,
    time = Instant.ofEpochMilli(timeMillis),
    amountPaise = amountPaise,
    currency = currency,
    kind = runCatching { TxnKind.valueOf(kind) }.getOrDefault(TxnKind.OTHER),
    rawType = rawType,
    bank = bank,
    accountLast4 = accountLast4,
    merchant = merchant,
    note = note,
    category = category,
    referenceNo = referenceNo,
    fromSms = fromSms,
)

fun CategoryRule.toEntity(origin: String) = CategoryRuleEntity(
    merchantKey = merchantKey, category = category, accountName = accountName, origin = origin,
)

fun BillReminder.toEntity(origin: String) = BillReminderEntity(
    name = name,
    amountPaise = amountPaise,
    accountLast4 = accountLast4?.takeLast(4),
    timeMillis = time?.toEpochMilli(),
    origin = origin,
)

fun CategoryDef.toEntity() = CategoryEntity(name = name, iconKey = iconKey)

/** Start (inclusive) and end (exclusive) of the calendar month that holds [now], in [zone]. */
fun monthRange(now: Instant, zone: ZoneId): Pair<Long, Long> {
    val start = ZonedDateTime.ofInstant(now, zone).toLocalDate().withDayOfMonth(1).atStartOfDay(zone)
    return start.toInstant().toEpochMilli() to start.plusMonths(1).toInstant().toEpochMilli()
}

/**
 * The time span a report on [month] needs: from the start of the month [lookbackMonths] before it
 * (for "typical") to the start of the month after. Start inclusive, end exclusive.
 */
fun reportRange(month: YearMonth, zone: ZoneId, lookbackMonths: Int = 6): Pair<Long, Long> =
    month.minusMonths(lookbackMonths.toLong()).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
        month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

/**
 * Turns the detector's pairs into rows that point at saved transactions. [idsBySourceRow] maps each
 * backup row number to the database id it was saved under. Pairs whose rows weren't saved are dropped.
 */
fun linkDuplicatePairs(
    pairs: List<DuplicateDetector.Pair>,
    idsBySourceRow: Map<Int, Long>,
    origin: String,
): List<DuplicatePairEntity> = pairs.mapNotNull { p ->
    val first = idsBySourceRow[p.first.sourceRow] ?: return@mapNotNull null
    val second = idsBySourceRow[p.second.sourceRow] ?: return@mapNotNull null
    DuplicatePairEntity(firstId = first, secondId = second, certain = p.certain, origin = origin)
}
