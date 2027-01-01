package com.inbakumar.finance.core.wealth

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 1.2.0: investments, allocation, owners and money owed back. Made-up figures only. */
class InvestmentsTest {
    private val day = LocalDate.of(2027, 1, 20)
    private fun price(code: String, rupees: Double, d: LocalDate = day) = Price(Investments.codeKey(code), Math.round(rupees * 100), d.toEpochDay())

    @Test
    fun allotmentsAddUnitsOnceAndStartNewHoldings() {
        var n = 0
        val first = Investments.mergeAllotments(
            emptyList(),
            listOf(Allotment("a1", "fund-x", "Fund X", HoldingKind.EQUITY_FUND, 10.0, 100_000, day.toEpochDay())),
        ) { "h${n++}" }
        assertEquals(1, first.size)
        val again = Investments.mergeAllotments(
            first,
            listOf(
                Allotment("a1", "fund-x", "Fund X", null, 10.0, 100_000, day.toEpochDay()),
                Allotment("a2", " FUND-X ", "Fund X", null, 5.0, 60_000, day.toEpochDay()),
            ),
        ) { "h${n++}" }
        assertEquals(1, again.size)
        assertEquals(15.0, again[0].units)
        assertEquals(160_000, again[0].costPaise)
        val prices = mapOf(Investments.codeKey("fund-x") to price("fund-x", 120.0))
        assertEquals(180_000, Investments.value(again[0], prices))
        // A scheme with no price keeps its typed value.
        val ppf = Holding("p", "PPF", HoldingKind.PPF, valuePaise = 500_000, costPaise = 400_000)
        assertEquals(500_000, Investments.value(ppf, prices))
    }

    @Test
    fun zonesAndOnlyRealChangesAlert() {
        val h = Holding("s", "Stock S", HoldingKind.STOCK, code = "S", units = 1.0, buyBelowPaise = 100_00, pauseAbovePaise = 200_00)
        assertEquals(Zone.BUY, Investments.zone(h, price("S", 90.0)))
        assertEquals(Zone.HOLD, Investments.zone(h, price("S", 150.0)))
        assertEquals(Zone.PAUSE, Investments.zone(h, price("S", 250.0)))
        assertNull(Investments.zone(h.copy(buyBelowPaise = null, pauseAbovePaise = null), price("S", 90.0)))
        assertEquals(listOf("s" to Zone.BUY), Investments.zoneChanges(mapOf("s" to Zone.HOLD), mapOf("s" to Zone.BUY)))
        assertTrue(Investments.zoneChanges(emptyMap(), mapOf("s" to Zone.BUY)).isEmpty())
        assertTrue(Investments.zoneChanges(mapOf("s" to Zone.BUY), mapOf("s" to Zone.HOLD)).isEmpty())
    }

    @Test
    fun monthlyInvestmentsAndAMissedOne() {
        fun d(m: Int, dd: Int) = LocalDate.of(2026, m, dd).toEpochDay()
        val debits = listOf(
            Investments.Debit("FUND HOUSE SIP", 500_000, d(10, 5)),
            Investments.Debit("FUND HOUSE SIP", 500_000, d(11, 6)),
            Investments.Debit("FUND HOUSE SIP", 500_000, d(12, 5)),
            Investments.Debit("ONE OFF BUY", 900_000, d(12, 20)),
        )
        val sips = Investments.sips(debits, LocalDate.of(2027, 1, 12))
        assertEquals(1, sips.size)
        assertEquals(5, sips[0].day)
        assertTrue(sips[0].missed)
        val paid = Investments.sips(debits + Investments.Debit("FUND HOUSE SIP", 500_000, LocalDate.of(2027, 1, 5).toEpochDay()), LocalDate.of(2027, 1, 12))
        assertFalse(paid[0].missed)
        assertEquals(LocalDate.of(2027, 2, 5).toEpochDay(), paid[0].nextEpochDay)
    }

    @Test
    fun allocationDriftAndOwners() {
        val w = Wealth(
            assets = listOf(Asset("g", "Gold", AssetKind.GOLD, 200_000, 0), Asset("h", "Home", AssetKind.PROPERTY, 5_000_000, 0, owner = Owner.JOINT, costPaise = 4_000_000)),
            holdings = listOf(Holding("f", "Fund", HoldingKind.EQUITY_FUND, costPaise = 600_000, owner = Owner.PARTNER)),
        )
        val byClass = Allocation.byClass(200_000, w, emptyMap(), null)
        val pct = Allocation.liquidPercents(byClass)
        assertEquals(60, pct[AssetClass.EQUITY])
        assertEquals(20, pct[AssetClass.CASH])
        assertEquals(mapOf(AssetClass.EQUITY to 0, AssetClass.DEBT to -20, AssetClass.GOLD to 10, AssetClass.CASH to 10), Allocation.drift(pct, Targets(60, 20, 10, 10)))
        assertTrue(Allocation.drift(pct, Targets(60, 20, 10, 20)).isEmpty())
        val owners = Allocation.byOwner(mapOf(Owner.YOU to 200_000L), w, emptyMap(), null)
        assertEquals(400_000, owners[Owner.YOU])
        assertEquals(5_000_000, owners[Owner.JOINT])
        val nw = NetWorth.of(listOf(200_000), emptyList(), w.copy(owed = listOf(Owed("o", "Claim", 50_000, createdEpochDay = 0))), day)
        assertEquals(200_000 + 5_200_000 + 600_000 + 50_000, nw.totalPaise)
    }

    @Test
    fun owedMoneyIsMatchedOnceByAmountAndName() {
        val owed = listOf(
            Owed("a", "Medical claim", 1_200_000, fromWhom = "Insurer Co", createdEpochDay = 10),
            Owed("b", "Shop refund", 50_000, createdEpochDay = 12),
        )
        val credits = listOf(
            OwedMatch.Credit("c0", 1_200_000, 9, "INSURER CO"),
            OwedMatch.Credit("c1", 1_200_000, 14, "SOMEONE"),
            OwedMatch.Credit("c2", 1_199_500, 15, "INSURER CO LTD"),
            OwedMatch.Credit("c3", 50_000, 13, "SHOP"),
        )
        val m = OwedMatch.match(owed, credits).toMap()
        assertEquals("c2", m["a"]?.key)
        assertEquals("c3", m["b"]?.key)
        assertTrue(OwedMatch.match(owed.map { it.copy(receivedEpochDay = 1) }, credits).isEmpty())
    }

    @Test
    fun anEntryDonRejectedNeverMatchesAgain() {
        val o = Owed("a", "Lent", 50_000, createdEpochDay = 10, notKeys = listOf("c1"))
        val credits = listOf(OwedMatch.Credit("c1", 50_000, 11, null), OwedMatch.Credit("c2", 50_000, 12, null))
        assertEquals("c2", OwedMatch.match(listOf(o), credits).single().second.key)
    }

    @Test
    fun pricesJsonKeepsTheNewest() {
        val x = Investments.codeKey("x")
        val old = mapOf(x to Price(x, 1000, 5))
        val kept = Investments.keepPrices(old, listOf(Price("x", 900, 4), Price("y", 50, 6)))
        assertEquals(1000L, kept[x]?.pricePaise)
        assertEquals(50L, Investments.pricesFromJson(Investments.pricesToJson(kept))[Investments.codeKey("y")]?.pricePaise)
    }
}
