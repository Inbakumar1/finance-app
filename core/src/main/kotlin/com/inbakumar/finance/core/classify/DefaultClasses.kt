package com.inbakumar.finance.core.classify

/**
 * P10 and P14 (1.1): Regular or Exceptional classes filled in so Don sets nothing. A category gets a
 * default class only when Don hasn't chosen one; a shop with travel words in its name is a trip.
 * Don's own choice for a spend, a shop or a category always wins over these.
 */
object DefaultClasses {
    private val regularWords = listOf(
        "bill", "utilit", "electric", "water", "gas", "broadband", "internet", "mobile", "recharge",
        "grocer", "vegetable", "milk", "dairy", "fuel", "petrol", "rent", "emi", "loan",
        "school", "education", "tuition", "fees", "subscription", "insurance", "maid", "toll", "fastag",
    )
    private val exceptionalWords = listOf("electronic", "gadget", "travel", "trip", "holiday", "gift", "wedding", "festival", "furniture")

    /** The default class for a category's name, or null when it could be either. */
    fun forCategory(name: String?): Regularity? {
        val n = name?.trim()?.lowercase()?.ifEmpty { null } ?: return null
        if (n == "uncategorised" || n == "misc" || n == "other") return null
        if (exceptionalWords.any { n.contains(it) }) return Regularity.EXCEPTIONAL
        if (regularWords.any { n.contains(it) }) return Regularity.REGULAR
        return null
    }

    /** Words in a shop's name that mean travel. "travel" can sit inside a longer name; the others are whole words. */
    private val travelInside = listOf("travel", "holiday", "irctc", "makemytrip", "goibibo", "cleartrip", "ixigo", "easemytrip", "airline", "airways", "redbus")
    private val travelWhole = setOf("tour", "tours", "yatra", "air", "flight", "flights", "railway", "railways")

    /** True when a shop's name says it sells travel: trips are one-offs, so they count as Exceptional. */
    fun isTravelShop(merchant: String?): Boolean {
        val m = merchant?.lowercase()?.trim()?.ifEmpty { null } ?: return false
        if (travelInside.any { m.contains(it) }) return true
        val words = m.split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
        return words.any { it in travelWhole }
    }
}
