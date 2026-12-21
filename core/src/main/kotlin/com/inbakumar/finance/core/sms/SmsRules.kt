package com.inbakumar.finance.core.sms

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The parts of the SMS rules that are plain data (sheet row 21): which sender codes belong to
 * which bank, and which phrases mark a bank SMS as a reminder rather than money. They live in
 * sms/sms-rules.json, so a new bank or phrase is a change to that file, not to the code.
 */
@Serializable
data class SmsRules(
    val version: Int,
    val note: String = "",
    val banks: List<BankCode>,
    val reminders: List<ReminderPhrase>,
) {
    @Serializable
    data class BankCode(val code: String, val bank: String)

    @Serializable
    data class ReminderPhrase(val phrase: String, val kind: String)

    companion object {
        private val json = Json { ignoreUnknownKeys = false }

        fun parse(text: String): SmsRules {
            val rules = json.decodeFromString(serializer(), text)
            require(rules.banks.isNotEmpty()) { "The SMS rules list no banks." }
            require(rules.banks.all { it.code.isNotBlank() && it.code == it.code.uppercase() }) { "Sender codes must be upper case." }
            require(rules.reminders.all { it.phrase == it.phrase.lowercase() }) { "Reminder phrases must be lower case." }
            return rules
        }

        /** The rules that ship with the app. */
        fun bundled(): SmsRules {
            val stream = SmsRules::class.java.getResourceAsStream("/sms/sms-rules.json") ?: error("SMS rules missing")
            return parse(stream.bufferedReader().use { it.readText() })
        }
    }
}
