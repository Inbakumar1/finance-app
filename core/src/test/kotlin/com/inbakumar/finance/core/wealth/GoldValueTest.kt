package com.inbakumar.finance.core.wealth

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GoldValueTest {
    private val today = LocalDate.of(2026, 12, 25)
    private val rates = GoldRates(today.toEpochDay(), rate24Paise = 800_000, rate22Paise = 735_000)

    @Test fun gramsTimesTheKaratRate() {
        val ring = Asset("a", "Ring", AssetKind.GOLD, 0, today.toEpochDay(), grams = 10.0, karat = 22)
        assertEquals(7_350_000, GoldValue.of(ring, rates))
    }

    @Test fun missingKaratRatesFollowFrom24k() {
        assertEquals(600_000, rates.perGram(18))
        assertEquals(400_000, rates.perGram(12))
    }

    @Test fun withoutRatesTheLastValueStays() {
        val ring = Asset("a", "Ring", AssetKind.GOLD, 5_000_000, today.toEpochDay(), grams = 10.0, karat = 22)
        assertEquals(5_000_000, GoldValue.of(ring, null))
    }

    @Test fun typedAssetsKeepTheirValue() {
        val fd = Asset("b", "FD", AssetKind.DEPOSIT, 1_000_000, today.toEpochDay(), grams = 10.0, karat = 22)
        assertFalse(fd.byWeight)
        assertEquals(1_000_000, GoldValue.of(fd, rates))
    }

    @Test fun ratesOlderThanThreeDaysAreStale() {
        assertFalse(rates.isStale(today.toEpochDay() + 3))
        assertTrue(rates.isStale(today.toEpochDay() + 4))
    }

    @Test fun netWorthUsesTheDaysGoldRate() {
        val w = Wealth(assets = listOf(Asset("a", "Chain", AssetKind.GOLD, 100, today.toEpochDay(), grams = 5.0, karat = 24)))
        val n = NetWorth.of(listOf(1_000), emptyList(), w, today, rates)
        assertEquals(4_000_000, n.assetsPaise)
        assertEquals(4_000_000, n.emergencyGoldPaise)
        assertEquals(4_001_000, n.totalPaise)
        assertEquals(4_000_000, n.assetsByKind[AssetKind.GOLD])
    }
}
