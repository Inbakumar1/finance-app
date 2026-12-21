package com.inbakumar.finance.core.device

/**
 * Phone-brand background guides (A6). Many Android brands stop apps in the background on top of
 * Android's own battery rules, so new bank SMS can wait until the app is opened. Each guide names
 * the brand's own switch in plain steps; menu names vary by version, so the steps stay short.
 */
object BrandGuide {
    data class Guide(val brand: String, val steps: List<String>, val hasAutostartPage: Boolean)

    fun of(manufacturer: String, brand: String = manufacturer): Guide? {
        val m = (manufacturer + " " + brand).lowercase()
        return when {
            "vivo" in m || "iqoo" in m -> Guide(
                "vivo and iQOO",
                listOf(
                    "Open the auto-start list below and switch Aagaaru on.",
                    "In Settings, Battery, Background power use, set Aagaaru to allow.",
                ),
                hasAutostartPage = true,
            )
            "xiaomi" in m || "redmi" in m || "poco" in m -> Guide(
                "Xiaomi, Redmi and POCO",
                listOf(
                    "Open the auto-start list below and switch Aagaaru on.",
                    "In the app's settings, Battery saver, choose No restrictions.",
                    "In Recent apps, pull Aagaaru down to lock it.",
                ),
                hasAutostartPage = true,
            )
            "oppo" in m || "realme" in m || "oneplus" in m -> Guide(
                "OPPO, realme and OnePlus",
                listOf(
                    "Open the auto-start list below and switch Aagaaru on.",
                    "In the app's settings, Battery usage, allow background activity.",
                ),
                hasAutostartPage = true,
            )
            "samsung" in m -> Guide(
                "Samsung",
                listOf(
                    "In Settings, Battery, Background usage limits, add Aagaaru to Never sleeping apps.",
                    "In the app's settings, Battery, choose Unrestricted.",
                ),
                hasAutostartPage = false,
            )
            "huawei" in m || "honor" in m -> Guide(
                "Huawei and Honor",
                listOf(
                    "In Settings, Battery, App launch, turn off Manage automatically for Aagaaru and allow all three switches.",
                ),
                hasAutostartPage = true,
            )
            "motorola" in m || "nokia" in m || "google" in m -> Guide(
                "This phone",
                listOf("In the app's settings, Battery, choose Unrestricted. Nothing else is needed."),
                hasAutostartPage = false,
            )
            else -> null
        }
    }
}
