package com.inbakumar.finance.core.rewards

/** Where Don is about to pay, as the reward rules see it. */
data class Place(
    val id: String,
    val label: String,
    val channel: Channel,
    val category: String = "OTHER",
    val merchantGroup: String? = null,
)

/**
 * One card's estimate for one payment. [valuePaise] is what the rewards are worth in rupees,
 * using the card's own unit value. [milestoneOnly] cards (movie cards) earn only on monthly spend totals.
 */
data class CardPick(
    val card: CardRules,
    val units: Double,
    val valuePaise: Long,
    val excluded: Boolean,
    val milestoneOnly: Boolean,
    /** True when this cycle's spends were counted (the card is linked), so caps and milestones are in. */
    val cycleCounted: Boolean = false,
    /** True when a cap already used up this cycle cut what this payment earns. */
    val capped: Boolean = false,
    /** Units this payment brings by reaching a milestone, already in [units]. */
    val milestoneUnits: Double = 0.0,
) {
    /** True when the variant or the point value still needs Don to confirm, so the figure may be off. */
    val unsure: Boolean get() = !card.variantConfirmed || !card.unitValueConfirmed
}

/**
 * Ranks Don's cards for one payment. Figures are estimates from the public reward rules
 * (see the rule book's sources and dates). A card linked to its account counts this cycle's spends,
 * so caps and milestones are in; an unlinked card assumes no cap is used up yet.
 */
object BestCard {
    val places: List<Place> = listOf(
        Place("online", "Any online shop", Channel.ONLINE),
        Place("offline", "Any shop in person", Channel.OFFLINE),
        Place("upi", "UPI QR at a shop", Channel.UPI),
        Place("amazon", "Amazon", Channel.ONLINE, merchantGroup = "AMAZON"),
        Place("flipkart", "Flipkart or Myntra", Channel.ONLINE, merchantGroup = "FLIPKART"),
        Place("swiggy", "Swiggy or Instamart", Channel.ONLINE, "DINING", "SWIGGY"),
        Place("tata", "Tata brands (Croma, BigBasket, Tata CLiQ)", Channel.ONLINE, merchantGroup = "TATA_BRANDS"),
        Place("airtel", "Airtel bill in Airtel Thanks", Channel.ONLINE, merchantGroup = "AIRTEL_THANKS_AIRTEL"),
        Place("utility_airtel", "Electricity or gas in Airtel Thanks", Channel.ONLINE, "UTILITY", "AIRTEL_THANKS_UTILITY"),
        Place("grocery", "Groceries", Channel.OFFLINE, "GROCERY"),
        Place("dining", "Restaurant", Channel.OFFLINE, "DINING"),
        Place("apparel", "Clothes", Channel.OFFLINE, "APPAREL"),
        Place("department", "Department store", Channel.OFFLINE, "DEPARTMENT_STORE"),
        Place("travel", "Flights or trains", Channel.ONLINE, "TRAVEL"),
        Place("hotel", "Hotel", Channel.ONLINE, "HOTEL"),
        Place("movies", "Movies", Channel.ONLINE, "ENTERTAINMENT"),
        Place("pvr_inox", "PVR INOX tickets", Channel.ONLINE, "ENTERTAINMENT", "PVR_INOX"),
        Place("utility", "Electricity, water or gas", Channel.ONLINE, "UTILITY"),
        Place("telecom", "Mobile or broadband bill", Channel.ONLINE, "TELECOM"),
        Place("insurance", "Insurance premium", Channel.ONLINE, "INSURANCE"),
        Place("fuel", "Fuel", Channel.OFFLINE, "FUEL"),
        Place("rent", "Rent", Channel.ONLINE, "RENT"),
    )

    private val shopWords = listOf(
        "amazon" to "amazon",
        "croma" to "tata", "bigbasket" to "tata", "tata cliq" to "tata", "tatacliq" to "tata", "westside" to "tata",
        "zudio" to "tata", "1mg" to "tata", "tanishq" to "tata", "taj" to "hotel",
        "airtel" to "airtel",
        "swiggy" to "swiggy", "instamart" to "swiggy", "zomato" to "dining", "restaurant" to "dining", "cafe" to "dining", "card_h" to "dining",
        "dmart" to "grocery", "blinkit" to "grocery", "zepto" to "grocery", "grocery" to "grocery",
        "myntra" to "flipkart", "ajio" to "apparel", "max fashion" to "apparel", "pantaloons" to "apparel",
        "shoppers stop" to "department", "lifestyle" to "department",
        "irctc" to "travel", "indigo" to "travel", "makemytrip" to "travel", "cleartrip" to "travel", "air india" to "travel",
        "pvr" to "pvr_inox", "inox" to "pvr_inox", "bookmyshow" to "movies",
        "petrol" to "fuel", "fuel" to "fuel", "hpcl" to "fuel", "indian oil" to "fuel", "bharat petroleum" to "fuel",
        "electricity" to "utility", "bescom" to "utility", "dhbvn" to "utility", "jvvnl" to "utility",
        "jio" to "telecom", "vodafone" to "telecom", "broadband" to "telecom",
        "lic" to "insurance", "insurance" to "insurance",
        "flipkart" to "flipkart", "nykaa" to "online", "meesho" to "online",
    )

    /**
     * One past card spend as the reward rules see it: the shop's words pick the place, and
     * Don's category name marks fuel and rent, which many cards leave out. A guess, like all of these.
     */
    fun spendOf(id: String, amountPaise: Long, merchant: String?, category: String?): Spend {
        val place = merchant?.let { placeForShop(it) }
        val c = category?.lowercase().orEmpty()
        val cat = when {
            "fuel" in c || "petrol" in c -> "FUEL"
            "rent" in c -> "RENT"
            else -> place?.category ?: "OTHER"
        }
        return Spend(id, amountPaise, place?.channel ?: Channel.OFFLINE, cat, place?.merchantGroup)
    }

    /** The place a typed shop name most likely means, or null when no word matches. */
    fun placeForShop(text: String): Place? {
        val t = text.lowercase().trim()
        if (t.length < 2) return null
        val id = shopWords.firstOrNull { (word, _) ->
            Regex("""(^|[^a-z0-9])""" + Regex.escape(word) + """($|[^a-z0-9])""").containsMatchIn(t)
        }?.second ?: return null
        return places.first { it.id == id }
    }

    /**
     * Ranks the cards for one payment. With [cycleSpends] for a card (its spends so far this
     * statement cycle, from its linked account), the figure is what this payment adds on top of
     * them: caps already used and milestones it reaches are counted (sheet rows 10 and 11).
     */
    fun rank(
        book: RewardRuleBook,
        place: Place,
        amountPaise: Long,
        profileFlags: Set<String> = emptySet(),
        cycleSpends: Map<String, List<Spend>> = emptyMap(),
    ): List<CardPick> {
        val engine = RewardEngine(profileFlags)
        val spend = Spend("one", amountPaise, place.channel, place.category, place.merchantGroup)
        return book.cards.map { card ->
            val cycle = cycleSpends[card.id] ?: return@map alone(engine, card, spend)
            val before = engine.estimateCycle(card, cycle)
            val after = engine.estimateCycle(card, cycle + spend)
            val units = (after.totalUnits - before.totalUnits).coerceAtLeast(0.0)
            val est = after.perSpend.last()
            val fresh = engine.estimateCycle(card.copy(caps = card.caps.filter { it.relativeToRule == null }), listOf(spend)).perSpend.first()
            CardPick(
                card = card,
                units = units,
                valuePaise = Math.round(units * card.unitValueRupees * 100),
                excluded = est.excluded,
                milestoneOnly = card.earn.isEmpty() && card.milestones.isNotEmpty(),
                cycleCounted = true,
                capped = est.units + 1e-9 < fresh.units,
                milestoneUnits = (after.milestoneUnits - before.milestoneUnits).coerceAtLeast(0.0),
            )
        // T18 (0.15.0): a card whose variant Don hasn't confirmed is never the recommendation: it ranks after every confirmed card.
        }.sortedWith(compareBy<CardPick> { !it.card.variantConfirmed }.thenByDescending { it.valuePaise }.thenBy { it.unsure }.thenBy { it.card.name })
    }

    private fun alone(engine: RewardEngine, card: CardRules, spend: Spend): CardPick {
        // Caps tied to the rest of the month's spending can't be judged from one payment.
        val cycle = engine.estimateCycle(card.copy(caps = card.caps.filter { it.relativeToRule == null }), listOf(spend))
        val est = cycle.perSpend.first()
        return CardPick(
            card = card,
            units = est.units,
            valuePaise = Math.round(est.units * card.unitValueRupees * 100),
            excluded = est.excluded,
            milestoneOnly = card.earn.isEmpty() && card.milestones.isNotEmpty(),
        )
    }
}
