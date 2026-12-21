package com.inbakumar.finance.core.accounts

/**
 * Pocket vs credit (#87): how much of this month's spending came from your own money (bank, UPI,
 * cash) and how much went on credit cards, with your savings balance and card room from bank SMS,
 * and a plain score. Everything is worked out on the phone from figures Aagaaru already has.
 */
object PocketCredit {
    /** One account's spend this month. [isCard] is true for a credit card. */
    data class Spend(val amountPaise: Long, val isCard: Boolean)

    enum class Level(val label: String) { BALANCED("Balanced"), WATCH("Watch"), STRETCHED("Stretched") }

    data class Result(
        val pocketPaise: Long,
        val creditPaise: Long,
        /** Savings across bank accounts, from the newest balance SMS of each; null when no SMS gave one. */
        val savingsPaise: Long?,
        /** Card room left, from the newest limit SMS of each card; null when no SMS gave one. */
        val cardRoomPaise: Long?,
        /** Card spend as a % of card spend plus room left: an estimate of how much of the limit is used. */
        val cardUsePercent: Int?,
        val score: Int,
        val level: Level,
        /** Why the score is what it is, one short line each, most important first. */
        val reasons: List<String>,
    ) {
        val totalPaise: Long get() = pocketPaise + creditPaise
        val creditShare: Float get() = if (totalPaise <= 0) 0f else creditPaise.toFloat() / totalPaise
    }

    /** Above this share of the card limit, card use starts to cost score (lenders watch 30%). */
    const val SAFE_CARD_USE = 30

    /** How the score works, in plain words, for the screen (#112). */
    val RULES = listOf(
        "Starts at 100.",
        "Cards over $SAFE_CARD_USE% used: up to 50 off. Used is worked out from your card limits and the latest SMS when you entered limits, otherwise from this month's card spend.",
        "Card dues (or, without dues, this month's card spend) more than your savings: 30 off.",
        "Spent more than came in this month: 20 off.",
        "Other bills due before your next month starts more than your savings left after card dues: 15 off.",
        "90% or more of spending on cards: 10 off.",
        "75 and up is Balanced, 50 to 74 Watch, under 50 Stretched.",
    )

    /**
     * [cardLimitPaise] is the sum of the limits Don entered (#113); with it and [cardRoomPaise] the
     * real amount used is known. [cardDuePaise] is from statement SMS. [moneyInPaise] and
     * [spentPaise] are this month's. Each extra figure is optional; without it the older estimate holds.
     */
    fun of(
        spends: List<Spend>,
        savingsPaise: Long?,
        cardRoomPaise: Long?,
        cardLimitPaise: Long? = null,
        cardDuePaise: Long? = null,
        moneyInPaise: Long? = null,
        spentPaise: Long? = null,
        /** #112: bills other than cards that are due, unpaid, before the next month (salary) starts. */
        billsDueBeforeSalaryPaise: Long? = null,
    ): Result {
        val pocket = spends.filter { !it.isCard }.sumOf { it.amountPaise }
        val credit = spends.filter { it.isCard }.sumOf { it.amountPaise }
        val use = if (cardLimitPaise != null && cardLimitPaise > 0 && cardRoomPaise != null) {
            (((cardLimitPaise - cardRoomPaise).coerceAtLeast(0) * 100) / cardLimitPaise).toInt()
        } else cardRoomPaise?.let { room ->
            val limit = room + credit
            if (limit > 0) ((credit * 100) / limit).toInt() else null
        }
        var score = 100
        val reasons = ArrayList<String>()
        if (use != null && use > SAFE_CARD_USE) {
            score -= (use - SAFE_CARD_USE).coerceAtMost(50)
            reasons += "Cards are about $use% used; under $SAFE_CARD_USE% is healthy."
        }
        if (savingsPaise != null && cardDuePaise != null) {
            if (cardDuePaise > savingsPaise) {
                score -= 30
                reasons += "Card dues are more than your savings balance."
            }
        } else if (savingsPaise != null && credit > savingsPaise) {
            score -= 30
            reasons += "This month's card spend is more than your savings balance."
        }
        if (moneyInPaise != null && spentPaise != null && moneyInPaise > 0 && spentPaise > moneyInPaise) {
            score -= 20
            reasons += "You spent more than came in this month."
        }
        if (savingsPaise != null && billsDueBeforeSalaryPaise != null && billsDueBeforeSalaryPaise > 0) {
            val left = savingsPaise - (cardDuePaise ?: 0L)
            if (billsDueBeforeSalaryPaise > left) {
                score -= 15
                reasons += "Bills due before your next month starts are more than your savings left after card dues."
            }
        }
        val total = pocket + credit
        if (total > 0) {
            val share = credit * 100 / total
            when {
                share >= 90 -> { score -= 10; reasons += "Almost everything went on cards ($share%)." }
                share <= 10 && credit == 0L -> reasons += "No card spends this month, so no card rewards either."
                else -> reasons += "$share% of spending went on cards."
            }
        }
        if (reasons.isEmpty()) reasons += "No spends this month yet."
        score = score.coerceIn(0, 100)
        val level = when {
            score >= 75 -> Level.BALANCED
            score >= 50 -> Level.WATCH
            else -> Level.STRETCHED
        }
        return Result(pocket, credit, savingsPaise, cardRoomPaise, use, score, level, reasons)
    }

    /** A card by its bank name ("HDFC Bank Card"), a card limit from SMS, or a card linked in Best card. */
    fun looksLikeCard(bank: String?, hasCardLimit: Boolean, linkedToCard: Boolean): Boolean =
        hasCardLimit || linkedToCard || bank?.contains("card", ignoreCase = true) == true
}
