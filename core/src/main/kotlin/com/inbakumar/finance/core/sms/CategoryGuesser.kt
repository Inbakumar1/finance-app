package com.inbakumar.finance.core.sms

/**
 * Picks a category for a new SMS spend: the category Don's past spends at the same merchant used
 * most. Null for a merchant not seen before; the spend then shows as Uncategorised for him to set,
 * and his choice is used for that merchant's later spends.
 *
 * The backup file's own merchant rules were tried too and left out: on a real backup they added fewer right guesses than wrong ones.
 */
class CategoryGuesser(
    /** Merchant as written on past spends, to its most used category. */
    history: Map<String, String>,
) {
    private val byMerchant: Map<String, String> = history.mapKeys { normalise(it.key) }.filterKeys { it.isNotEmpty() }

    fun guess(merchant: String?): String? {
        val key = normalise(merchant ?: return null)
        return if (key.isEmpty()) null else byMerchant[key]
    }

    companion object {
        /** Lower case, letters and digits only, so "AMAZON PAY IN" and "amazon-pay in" match. */
        fun normalise(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }.take(40)
    }
}
