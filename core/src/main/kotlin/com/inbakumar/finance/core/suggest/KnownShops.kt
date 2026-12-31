package com.inbakumar.finance.core.suggest

/**
 * 1.1.1 (R9): a starting category for well-known kinds of shop, so a new phone's first questions offer a
 * real answer and not only "Other…". Words only, matched in the shop's name; Don's own choices always
 * come first, and each answer he gives is used for that shop from then on.
 */
object KnownShops {
    private val rules: List<Pair<String, List<String>>> = listOf(
        "Food" to listOf("swiggy", "zomato", "restaurant", "cafe", "dhaba", "bakery", "pizza", "biryani", "eazydiner", "kitchen", "hotel"),
        "Groceries" to listOf("blinkit", "zepto", "bigbasket", "instamart", "dmart", "grocer", "kirana", "supermarket", "jiomart", "more retail", "milk", "dairy"),
        "Fuel" to listOf("petrol", "fuel", "indian oil", "iocl", "hpcl", "bpcl", "filling station", "service station", "cng"),
        "Health" to listOf("pharma", "pharmacy", "chemist", "medical", "hospital", "clinic", "apollo", "medplus", "netmeds", "1mg", "diagnostic", "lab"),
        "Shopping" to listOf("amazon", "flipkart", "myntra", "ajio", "nykaa", "meesho", "decathlon", "lifestyle", "reliance trends", "croma", "store", "mart"),
        "Travel" to listOf("irctc", "uber", "ola", "rapido", "makemytrip", "goibibo", "indigo", "air india", "redbus", "metro", "fastag", "toll", "parking"),
        "Bills" to listOf("airtel", "jio", "vodafone", "vi ", "bsnl", "electricity", "power", "broadband", "recharge", "gas", "water", "dth"),
    )

    /** The likely category for [shop], or null when its name says nothing. */
    fun categoryFor(shop: String?): String? {
        val name = " " + (shop ?: return null).lowercase().replace(Regex("""[^a-z0-9 ]"""), " ").replace(Regex("""\s+"""), " ").trim() + " "
        return rules.firstOrNull { (_, words) -> words.any { w -> Regex("""(?<![a-z])""" + Regex.escape(w.trim()) + """(?![a-z])""").containsMatchIn(name) } }?.first
    }

    /** The starter categories a new phone has. */
    val STARTERS = listOf("Food", "Groceries", "Fuel", "Health", "Shopping", "Travel", "Bills", "Misc")
}
