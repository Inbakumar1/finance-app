package com.inbakumar.finance.core.rewards

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * The cards the user says they hold (#90, A8): picked by name from the bundled catalogue, or typed
 * in by hand ("Other") with a simple % back. Kept on the phone. A rules file the user loaded still
 * wins for any card it also lists.
 */
@Serializable
data class MyCards(
    val catalogue: List<String> = emptyList(),
    val own: List<OwnCard> = emptyList(),
) {
    @Serializable
    data class OwnCard(val name: String, val percentBack: Double)

    fun withCatalogue(id: String) = copy(catalogue = (catalogue + id).distinct())
    fun withOwn(name: String, percent: Double) =
        copy(own = own.filterNot { it.name.equals(name.trim(), true) } + OwnCard(name.trim().take(40), percent.coerceIn(0.0, 50.0)))
    fun without(idOrName: String) = copy(catalogue = catalogue - idOrName, own = own.filterNot { it.name == idOrName })

    val isEmpty: Boolean get() = catalogue.isEmpty() && own.isEmpty()

    /** One rule book from the user's file (if any), the picked catalogue cards and the typed ones. */
    fun merge(file: RewardRuleBook?, catalogueBook: RewardRuleBook): RewardRuleBook? {
        val fromFile = file?.cards.orEmpty()
        val taken = fromFile.map { it.id }.toSet() + fromFile.map { it.name.lowercase() }
        val picked = catalogueBook.cards.filter { it.id in catalogue && it.id !in taken && it.name.lowercase() !in taken }
        val typed = own.mapIndexed { i, c ->
            CardRules(
                id = "own_$i", name = c.name, issuer = "Added by you",
                variantConfirmed = true, confidence = Confidence.LOW,
                unitValueRupees = 1.0, unitValueConfirmed = true, unitName = "back (₹)",
                earn = listOf(EarnRule("base", c.percentBack)),
                notes = listOf("Typed in by you: ${c.percentBack}% back on everything."),
            )
        }
        val cards = fromFile + picked + typed
        if (cards.isEmpty()) return null
        return RewardRuleBook(
            draftDate = file?.draftDate ?: catalogueBook.draftDate,
            status = file?.status ?: catalogueBook.status,
            cycleNote = file?.cycleNote ?: catalogueBook.cycleNote,
            cards = cards,
        )
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun fromJson(text: String?): MyCards = text?.let { runCatching { json.decodeFromString<MyCards>(it) }.getOrNull() } ?: MyCards()
        fun toJson(cards: MyCards): String = json.encodeToString(cards)

        /** Catalogue cards whose name or bank contains every word typed, best first. */
        fun search(catalogueBook: RewardRuleBook, typed: String): List<CardRules> {
            val words = typed.lowercase().split(Regex("""\s+""")).filter { it.isNotBlank() }
            if (words.isEmpty()) return catalogueBook.cards
            return catalogueBook.cards
                .filter { c -> val hay = (c.name + " " + c.issuer).lowercase(); words.all { it in hay } }
                .sortedBy { c -> if (c.name.lowercase().startsWith(words.first())) 0 else 1 }
        }
    }
}
