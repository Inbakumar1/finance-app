package com.inbakumar.finance.core.datasafety

import java.security.SecureRandom
import kotlin.math.ln

/**
 * Second audit Y12: helps Don pick a strong backup password. [suggest] makes a passphrase of four
 * made-up words, each three random syllables (about 80 bits in all), easy to say and type. [rate]
 * gives a rough strength for any password. PBKDF2 with 600,000 rounds stays as the lock (E2).
 */
object Passphrase {
    enum class Strength { WEAK, FAIR, STRONG }

    private const val CONSONANTS = "bdgjklmnprstvyz"
    private const val VOWELS = "aeiou"

    /** Four words of three syllables, joined by hyphens, like "kavelu-tomari-...". */
    fun suggest(random: SecureRandom = SecureRandom(), words: Int = 4): String =
        (1..words).joinToString("-") {
            (1..3).joinToString("") { "" + CONSONANTS[random.nextInt(CONSONANTS.length)] + VOWELS[random.nextInt(VOWELS.length)] }
        }

    /** About how many bits of guessing [password] takes: its length times the size of the character sets it uses. */
    fun bits(password: CharSequence): Double {
        if (password.isEmpty()) return 0.0
        var pool = 0
        if (password.any { it.isLowerCase() }) pool += 26
        if (password.any { it.isUpperCase() }) pool += 26
        if (password.any { it.isDigit() }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        // The same character over and over adds little.
        val distinct = password.toSet().size
        val effective = minOf(password.length.toDouble(), distinct * 1.5)
        return effective * ln(pool.toDouble().coerceAtLeast(2.0)) / ln(2.0)
    }

    fun rate(password: CharSequence): Strength = when {
        password.length < BackupCrypto.MIN_PASSWORD || bits(password) < 45 -> Strength.WEAK
        bits(password) < 65 -> Strength.FAIR
        else -> Strength.STRONG
    }
}
