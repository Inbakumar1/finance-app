package com.inbakumar.finance.core.ai

/**
 * What Aagaaru hands to the user's own AI app (#85, #94). Nothing leaves the phone by itself: the
 * user sees this text first and sends it with Android's share sheet. Before that, [clean] takes out
 * anything that looks like a card, account or phone number, a security code or an email address,
 * so only totals, categories and shop names go.
 */
object AiShare {
    /** An AI app the user can pick. [packageName] is null for "another app" (the share sheet). */
    enum class App(val key: String, val label: String, val packageName: String?) {
        CHATGPT("chatgpt", "ChatGPT", "com.openai.chatgpt"),
        CLAUDE("claude", "Claude", "com.anthropic.claude"),
        OTHER("other", "Another AI app", null),
        ;

        companion object {
            fun of(key: String?): App = entries.firstOrNull { it.key == key } ?: CHATGPT
        }
    }

    private val email = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    // XX1234, xx 1234, **1234, ••1234, ending 1234, a/c 1234, card 1234
    private val masked = Regex("""(?i)(?:[x*•]{2,}\s?|ending\s+(?:in\s+)?|a/?c\s*(?:no\.?\s*)?|acct?\s*|card\s+(?:no\.?\s*)?)\d{3,6}""")
    // Long digit runs (cards, accounts, phones), with optional spaces or dashes inside.
    private val longNumber = Regex("""\b\d(?:[ -]?\d){8,}\b""")
    // "OTP 123456", "code: 1234", "CVV 123"
    private val code = Regex("""(?i)\b(?:otp|code|cvv|pin)\b\W{0,3}\d{3,8}""")

    fun clean(text: String): String = text
        .replace(email, "[email]")
        .replace(code, "[code]")
        .replace(masked, "[number]")
        .replace(longNumber, "[number]")

    /** The note that goes in front of the figures, so the AI knows what it is reading. */
    fun prompt(question: String, figures: String): String = buildString {
        append(question.trim()).append("\n\n")
        append("Here are my spending figures from my Aagaaru app (amounts in Indian rupees):\n\n")
        append(clean(figures).trim()).append('\n')
    }

    const val DEFAULT_QUESTION =
        "Please read my spending summary below. Tell me in plain words what changed, where I could save, " +
            "and anything that looks unusual."
}
