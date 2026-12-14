package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class FxRateEngineTest {

    private val zone = ZoneOffset.UTC
    private val dec10 = LocalDate.of(2026, 12, 10).atTime(12, 0).toInstant(zone).toEpochMilli()

    @Test
    fun convertsMultiCurrencyPaiseAccuratelyAndPreservesSameCurrency() {
        val rates = mapOf("INR" to 1.0, "USD" to 85.0, "EUR" to 90.0)
        // Same currency -> exact identity
        assertEquals(123_456L, FxRateStore.convertPaise(123_456L, "INR", "INR", rates))
        // $100.00 -> ₹8,500.00
        assertEquals(850_000L, FxRateStore.convertPaise(10_000L, "USD", "INR", rates))
        // ₹8,500.00 -> $100.00
        assertEquals(10_000L, FxRateStore.convertPaise(850_000L, "INR", "USD", rates))
        // Symbol resolution
        assertEquals("USD", FxRateStore.resolveCodeFromSymbol("$"))
        assertEquals("INR", FxRateStore.resolveCodeFromSymbol("₹"))
        assertEquals("EUR", FxRateStore.resolveCodeFromSymbol("€"))
    }

    @Test
    fun netWorthEngineConvertsMultiCurrencyWalletsIntoDisplayCurrency() {
        val rates = mapOf("INR" to 1.0, "USD" to 80.0)
        val wallets = listOf(
            WalletEntity(id = 1L, name = "Indian Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "US Savings", currencySymbol = "$", initialBalance = 100.0, initialBalancePaise = 10_000L)
        )
        val nwInr = NetWorthEngine.compute(
            wallets = wallets,
            transactions = emptyList(),
            nowMillis = dec10,
            zoneId = zone,
            displayCurrencyCode = "INR",
            ratesToInr = rates
        )
        // ₹10,000 + ($100 * 80 = ₹8,000) = ₹18,000
        assertEquals(1_800_000L, nwInr.netWorthPaise)
        assertEquals("₹", nwInr.currencySymbol)

        val nwUsd = NetWorthEngine.compute(
            wallets = wallets,
            transactions = emptyList(),
            nowMillis = dec10,
            zoneId = zone,
            displayCurrencyCode = "USD",
            ratesToInr = rates
        )
        // ₹10,000 / 80 ($125) + $100 = $225
        assertEquals(22_500L, nwUsd.netWorthPaise)
        assertEquals("$", nwUsd.currencySymbol)
    }
}
