package com.inbakumar.finance.core.sms

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * "Teach me this SMS" (A5): when a bank SMS can't be read, the user shows Aagaaru which amount is
 * the money and which way it went. Aagaaru keeps the message's wording (its words, not its numbers)
 * and reads the next SMS worded the same way. Kept on the phone only.
 */
object TaughtSms {
    @Serializable
    data class Rule(
        val bank: String,
        /** The message's words in lower case, without numbers: its template. */
        val words: List<String>,
        /** Which rupee amount in the message is the money (0 for the first). */
        val amountIndex: Int,
        val moneyIn: Boolean,
        val merchant: String? = null,
        /** [MONEY] (a spend or money in), [BILL] (a card bill due, #127) or [NOT_MONEY] (skip it, #128). */
        val kind: String = MONEY,
    )

    const val MONEY = "money"
    const val BILL = "bill"
    const val NOT_MONEY = "not money"

    data class Amount(val text: String, val paise: Long)

    private val amountRe = Regex("""(?:rs\.?|inr|₹)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val wordRe = Regex("""[A-Za-z]{3,}""")
    private const val SAME = 0.75

    /** The rupee amounts in [body], in order. */
    fun amounts(body: String): List<Amount> =
        amountRe.findAll(body).mapNotNull { m -> toPaise(m.groupValues[1])?.let { Amount(m.value.trim(), it) } }.toList()

    fun words(body: String): List<String> = wordRe.findAll(body).map { it.value.lowercase() }.distinct().toList()

    fun teach(bank: String, body: String, amountIndex: Int, moneyIn: Boolean, merchant: String?, kind: String = MONEY): Rule {
        require(kind in setOf(MONEY, BILL, NOT_MONEY)) { "Unknown kind $kind" }
        return Rule(bank, words(body), amountIndex, moneyIn && kind == MONEY, merchant?.trim()?.ifEmpty { null }?.takeIf { kind == MONEY }, kind)
    }

    /** The best matching rule for [body], whatever its kind, or null. */
    fun match(bank: String, body: String, rules: List<Rule>): Rule? {
        val w = words(body)
        return rules.filter { it.bank == bank }
            .map { it to likeness(it.words, w) }
            .filter { it.second >= SAME }
            .maxByOrNull { it.second }?.first
    }

    /**
     * 1.1.1 (T4): true when Don said a message worded like [body] from [bank] is not a transaction. Even an
     * SMS that reads as money is then skipped, so the match is stricter than for teaching ([STRICT]): a real
     * spend in the same bank's usual wording is never caught by it.
     */
    fun skips(bank: String, body: String, rules: List<Rule>): Boolean {
        val w = words(body)
        return rules.any { it.kind == NOT_MONEY && it.bank == bank && likeness(it.words, w) >= STRICT }
    }

    const val STRICT = 0.9

    /** How alike two word lists are, 0 to 1. */
    fun likeness(a: List<String>, b: List<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val sa = a.toSet()
        val sb = b.toSet()
        return (sa intersect sb).size.toDouble() / (sa union sb).size
    }

    /** The money in [body] by the best matching rule, or null. */
    fun read(bank: String, body: String, rules: List<Rule>): Pair<Rule, Long>? {
        val rule = match(bank, body, rules) ?: return null
        val amount = amounts(body).getOrNull(rule.amountIndex) ?: return null
        return rule to amount.paise
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun toJson(rules: List<Rule>): String = json.encodeToString(rules)

    fun fromJson(text: String): List<Rule> = runCatching { json.decodeFromString<List<Rule>>(text) }.getOrDefault(emptyList())

    private fun toPaise(text: String): Long? {
        val clean = text.replace(",", "").trimEnd('.')
        val parts = clean.split('.')
        val rupees = parts[0].toLongOrNull() ?: return null
        val paise = parts.getOrNull(1)?.padEnd(2, '0')?.take(2)?.toLongOrNull() ?: 0
        return rupees * 100 + paise
    }
}
