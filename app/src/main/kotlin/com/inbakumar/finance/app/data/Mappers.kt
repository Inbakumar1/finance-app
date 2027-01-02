package com.inbakumar.finance.app.data

import com.inbakumar.finance.core.period.FinMonth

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

/** Transactions Don adds himself with the + button. An import never touches them. */
const val ORIGIN_MANUAL = "manual"

/** Rows from a bank or app CSV export, mapped by the user (A16). */
const val ORIGIN_CSV = "csv"

/** 1.3.0: rows from a UPI app's statement (Excel or CSV), and from a payment screenshot. */
const val ORIGIN_STATEMENT = "statement"
const val ORIGIN_SCREENSHOT = "screenshot"

/** 1.4.0 (C3): a purchase or refund read from a credit card statement PDF. */
const val ORIGIN_CARD_STATEMENT = "card-statement"

/** 1.3.0: a possible repeat found by an import, waiting on Don. */
const val ORIGIN_IMPORT_CHECK = "import-check"

/** Transactions read from bank SMS on the phone. A backup import removes the ones it also holds. */
const val ORIGIN_SMS = "sms"

/** Review pairs of an SMS spend and an imported row it may be (card digits missing on one side). */
const val ORIGIN_SMS_IMPORT = "sms-import"

/** Entries read from another app's backup file for a compare-only check (F25); never saved. */
const val ORIGIN_COMPARE = "compare"

/**
 * Don's choices in Settings that change how every total is counted. Loaded from AppSettings when
 * the app starts and whenever he changes one; read by every query below.
 */
object Period {
    /** Day the spending month starts on, 1 to 28. */
    @Volatile var startDay: Int = 1

    /** Complete months the "average" is taken over: 3, 6 or 12. */
    @Volatile var averageMonths: Int = 6

    /** Cash taken out at an ATM counts as spending. */
    @Volatile var cashIsSpend: Boolean = false

    /** #110: days early a salary can land and still count in the next month (0 = off). */
    @Volatile var salaryEarlyDays: Int = 0

    /** [salaryEarlyDays] in milliseconds, for the money-in queries. */
    val salaryEarlyMillis: Long get() = salaryEarlyDays * 86_400_000L
}

private val BASE_SPEND_KINDS: List<String> = TxnKind.entries.filter { it.isSpend }.map { it.name }
private val SPEND_KINDS_WITH_CASH: List<String> = BASE_SPEND_KINDS + TxnKind.ATM.name

/** Kinds that count as spending, stored by name in the database. ATM withdrawals count when Don says so. */
val SPEND_KINDS: List<String> get() = if (Period.cashIsSpend) SPEND_KINDS_WITH_CASH else BASE_SPEND_KINDS

/** Money in for the Aagaaru meter: salary and other credits, refunds and cashback. Card bill payments and transfers are not. */
/** 1.1 (P8): loan repayments, money out that is never a spend. */
val LOAN_KINDS: List<String> = listOf(TxnKind.LOAN_EMI.name)
/** 1.1 (P16a): money invested (SIPs, funds, PPF, NPS), money out that is kept. */
val INVESTED_KINDS: List<String> = listOf(TxnKind.INVESTED.name)
val MONEY_IN_KINDS: List<String> = listOf(TxnKind.INCOME, TxnKind.REFUND, TxnKind.CASHBACK).map { it.name }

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

/** Start (inclusive) and end (exclusive) of the spending month that holds [now], in [zone]. */
fun monthRange(now: Instant, zone: ZoneId): Pair<Long, Long> =
    FinMonth.bounds(FinMonth.of(ZonedDateTime.ofInstant(now, zone).toLocalDate(), Period.startDay), zone, Period.startDay)

/** Start (inclusive) and end (exclusive) of [month]'s spending period. */
fun monthBounds(month: YearMonth, zone: ZoneId): Pair<Long, Long> = FinMonth.bounds(month, zone, Period.startDay)

/** The spending month today falls in. */
fun currentMonth(zone: ZoneId): YearMonth = FinMonth.of(java.time.LocalDate.now(zone), Period.startDay)

/**
 * The time span a report on [month] needs: from the start of the month [lookbackMonths] before it
 * (for "typical") to the start of the month after. Start inclusive, end exclusive.
 */
fun reportRange(month: YearMonth, zone: ZoneId, lookbackMonths: Int = 6): Pair<Long, Long> =
    monthBounds(month.minusMonths(lookbackMonths.toLong()), zone).first to monthBounds(month, zone).second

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

/**
 * Identifies one spend across two backup files by what it is, not by its row number or id,
 * which both change when the other app writes a new backup.
 */
fun spendKey(t: TransactionEntity): String = listOf(
    t.timeMillis, t.amountPaise, t.kind, t.bank.orEmpty().trim().uppercase(), t.accountLast4.orEmpty(),
    shopKeyPart(t.merchant), t.referenceNo.orEmpty().trim(),
).joinToString("|")

/**
 * The shop part of a [spendKey]: the tidied name (#97), lower case, so a key made before 0.10.0's
 * name clean-up and one made after it agree once [tidySpendKey] has rewritten the old one.
 */
fun shopKeyPart(merchant: String?): String =
    com.inbakumar.finance.core.names.ShopName.tidy(merchant)?.trim()?.lowercase().orEmpty()

/** Rewrites a key saved before 0.10.0 with the tidied shop part; other keys come back unchanged. */
fun tidySpendKey(key: String): String {
    val parts = key.split("|")
    if (parts.size != 7) return key
    return parts.toMutableList().also { it[5] = shopKeyPart(parts[5]) }.joinToString("|")
}

fun pairKey(first: TransactionEntity, second: TransactionEntity): String = spendKey(first) + "#" + spendKey(second)

/** A duplicate call carried over from the previous import: which pair, what Don said and when. */
data class CarriedDecision(val decision: String, val decidedAtMillis: Long?)

/** Don's earlier calls keyed by [pairKey]. Pending pairs and pairs whose rows are gone are left out. */
fun carriedDecisions(decided: List<DuplicatePairWithSpends>): Map<String, CarriedDecision> =
    decided.mapNotNull { d ->
        val a = d.first ?: return@mapNotNull null
        val b = d.second ?: return@mapNotNull null
        if (d.pair.decision == DECISION_PENDING) return@mapNotNull null
        pairKey(a, b) to CarriedDecision(d.pair.decision, d.pair.decidedAtMillis)
    }.toMap()

/** New pairs that match a carried call take Don's decision back; the rest stay pending. */
fun applyCarriedDecisions(
    pairs: List<DuplicatePairEntity>,
    byId: Map<Long, TransactionEntity>,
    carried: Map<String, CarriedDecision>,
): List<DuplicatePairEntity> {
    if (carried.isEmpty()) return pairs
    return pairs.map { p ->
        val a = byId[p.firstId] ?: return@map p
        val b = byId[p.secondId] ?: return@map p
        val c = carried[pairKey(a, b)] ?: return@map p
        p.copy(decision = c.decision, decidedAtMillis = c.decidedAtMillis)
    }
}

/** One choice in the Add transaction screen's Type list: its label and the kind it is saved as. */
data class EntryType(val label: String, val kind: String)

/**
 * The types Don can pick when adding a transaction. Cash received counts as money
 * in. A Khata entry type is left out, as Don chose on 19 Dec.
 */
val ENTRY_TYPES: List<EntryType> = listOf(
    EntryType("Expense", "EXPENSE"),
    EntryType("Income", "INCOME"),
    EntryType("Transfer", "TRANSFER"),
    EntryType("ATM withdrawal", "ATM"),
    EntryType("Cash received", "INCOME"),
    EntryType("Cashback", "CASHBACK"),
    EntryType("Refund", "REFUND"),
)

/**
 * P12 (1.1): one bill can come from the backup, a statement SMS and an email under three names. Active
 * copies of one bill (same bank and due date, and the same card digits or amount; see BillGroups) are
 * shown, reminded and counted once. The copy kept is the one Don set or edited, else the one with card
 * digits, else the SMS copy. Nothing is deleted, and turned-off bills pass through as they are.
 */
fun List<BillEntity>.oneEach(): List<BillEntity> {
    val active = filter { it.active }
    if (active.size < 2) return this
    val groups = com.inbakumar.finance.core.bills.BillGroups.group(active.map { it.face() })
    val dropped = HashSet<Long>()
    for (g in groups) {
        if (g.size < 2) continue
        val members = g.mapNotNull { f -> active.firstOrNull { it.id == f.id } }
        val keep = members.maxByOrNull { billRank(it) } ?: continue
        members.filter { it.id != keep.id }.forEach { dropped += it.id }
    }
    return if (dropped.isEmpty()) this else filterNot { it.id in dropped }
}

/** The other active copies of [bill] in [all] (P12), so marking one paid marks them all. */
fun billCopies(all: List<BillEntity>, bill: BillEntity): List<BillEntity> {
    val f = bill.face()
    return all.filter { it.active && it.id != bill.id && com.inbakumar.finance.core.bills.BillGroups.same(f, it.face()) }
}

private fun BillEntity.face() = com.inbakumar.finance.core.bills.BillGroups.Face(id, name, accountLast4, nextDueEpochDay, amountPaise)

private fun billRank(b: BillEntity): Int =
    (if (b.edited) 8 else 0) + (if (b.source == BILL_MANUAL) 4 else 0) +
        (if (!b.accountLast4.isNullOrBlank()) 2 else 0) + (if (b.source == BILL_SMS) 1 else 0)
