package com.inbakumar.finance.core.names

/**
 * Turns a raw shop field into a name a person can read (#97, 21 Dec 2026). The raw field can hold
 * bank wording copied by an SMS reader or another app: "by UPI 123456…", "If not you, call…",
 * "Not You? Call…/SMS BLOCK…", dates, phone and reference numbers. Those are cut away; capital
 * names are written in normal case; what is left is the name, or null when nothing readable is left.
 *
 * A UPI handle ("ab12@pty", "*j5m9@okaxis") is not a name: [clean] returns null for it and
 * [upiHandle] gives it back for the detail line.
 */
object ShopName {
    private val bankWording = listOf(
        Regex("""(?i)\bif\s+not\s+(?:you|done\s+by\s+you)\b.*"""),
        Regex("""(?i)\bnot\s+you\??.*"""),
        Regex("""(?i)\b(?:call|sms|block|report|dispute)\b.*\d{6,}.*"""),
        Regex("""(?i)\bsms\s+block\b.*"""),
        Regex("""(?i)\b(?:avl|avbl|available)\.?\s*(?:bal|lmt|limit|balance)\b.*"""),
        Regex("""(?i)\bby\s+upi\b\s*[\d•x*]*"""),
        Regex("""(?i)\b(?:upi\s*)?ref(?:erence)?\.?\s*(?:no\.?)?\s*[:#-]?\s*[a-z0-9]*\d{5,}[a-z0-9]*"""),
        Regex("""(?i)\b(?:on|dt\.?|date)\s+\d{1,2}[-/.]\d{1,2}(?:[-/.]\d{2,4})?\b.*"""),
        Regex("""\b\d{1,2}[-/]\d{1,2}[-/]\d{2,4}\b"""),
        Regex("""(?i)\b(?:on\s+)?\d{1,2}-[a-z]{3}-\d{2,4}\b"""),
        Regex("""[•x*X]*\d{5,}"""),
        // #124: bank batch and reference text on salary and other credits ("Info: Batchid:00…").
        Regex("""(?i)\b(?:batch\s*id|batchid|batch\s*no|txn\s*id|txnid|utr|imps|neft|rtgs)\b\s*[:#.-]?\s*[a-z0-9]*"""),
        Regex("""(?i)^\s*info\s*[:-]\s*"""),
    )

    private val upiRe = Regex("""(?i)^\*?[a-z0-9._*-]{2,}@[a-z]{2,}$""")
    private val keepUpper = setOf("UPI", "ATM", "EMI", "SBI", "HDFC", "ICICI", "IRCTC", "LIC", "BSNL", "KFC", "IKEA", "PVR", "INOX", "TV", "DTH", "HP", "BP", "IOCL", "BPCL", "HPCL", "IGL", "MG", "BMW", "OLA", "ITC", "DMART", "MRF")
    private val genericOnly = setOf("upi", "transfer", "uncategorised", "uncategorized", "misc", "others", "other", "payment", "info", "na", "n/a",
        // #123: words a bank writes where it has no shop name.
        "merchant", "merchant site", "merchant website", "online merchant", "pos", "pos merchant", "ecom", "e-commerce", "via yono", "yono",
    )

    /** The readable name in [raw], or null when there is none. */
    fun clean(raw: String?): String? {
        var t = raw?.replace(Regex("""\s+"""), " ")?.trim() ?: return null
        if (t.isEmpty()) return null
        if (upiRe.matches(t)) return null
        for (re in bankWording) t = re.replace(t, " ")
        t = t.replace(Regex("""\s+"""), " ").trim().trim('.', ',', ';', ':', '-', '/', '?', '*', ' ')
        if (t.length < 2 || t.none(Char::isLetter)) return null
        if (t.lowercase() in genericOnly) return null
        if (upiRe.matches(t)) return null
        return normalCase(t).take(40)
    }

    /**
     * What to store as the shop: the readable name, or the UPI handle when that is all there is
     * (it still tells one payee from another for categories). Null when neither is left.
     */
    fun tidy(raw: String?): String? = upiHandle(raw) ?: clean(raw)

    /** The UPI handle in [raw] ("*j5m9@pty"), for the detail line, or null. */
    fun upiHandle(raw: String?): String? = raw?.trim()?.takeIf { upiRe.matches(it) }

    /** "AMAZON PAY INDIA" becomes "Amazon Pay India"; short known initials such as "SBI" stay as they are. */
    fun normalCase(text: String): String {
        val letters = text.filter(Char::isLetter)
        if (letters.isEmpty() || letters.any(Char::isLowerCase)) return text
        return text.split(' ').joinToString(" ") { w ->
            val core = w.filter(Char::isLetter)
            when {
                core.uppercase() in keepUpper -> w
                core.length <= 1 -> w
                else -> w.lowercase().replaceFirstChar { it.uppercase() }
            }
        }
    }
}
