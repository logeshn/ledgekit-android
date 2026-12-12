package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CurrencyCatalogTest {

    @Test
    fun resolveIsoCode_mapsCommonSymbolsAndCodes() {
        assertEquals("INR", CurrencyCatalog.resolveIsoCode("₹"))
        assertEquals("INR", CurrencyCatalog.resolveIsoCode("Rs."))
        assertEquals("USD", CurrencyCatalog.resolveIsoCode("$"))
        assertEquals("EUR", CurrencyCatalog.resolveIsoCode("€"))
        assertEquals("GBP", CurrencyCatalog.resolveIsoCode("£"))
        assertEquals("AED", CurrencyCatalog.resolveIsoCode("AED"))
        assertEquals("SGD", CurrencyCatalog.resolveIsoCode("S$"))
    }

    @Test
    fun computeSubtotals_separatesMultipleCurrenciesCleanly() {
        val wallets = listOf(
            WalletEntity(id = 1L, name = "Personal", currencySymbol = "₹", initialBalance = 10000.0),
            WalletEntity(id = 2L, name = "Business", currencySymbol = "INR", initialBalance = 5000.0),
            WalletEntity(id = 3L, name = "Travel USD", currencySymbol = "$", initialBalance = 250.0)
        )
        val balances = mapOf(1L to 12000.0, 2L to 8000.0, 3L to 300.0)

        val subtotals = CurrencyCatalog.computeSubtotals(wallets, balances)
        assertEquals(2, subtotals.size)

        assertEquals("INR", subtotals[0].isoCode)
        assertEquals(20000.0, subtotals[0].totalBalance, 0.01)
        assertEquals(2, subtotals[0].walletCount)

        assertEquals("USD", subtotals[1].isoCode)
        assertEquals(300.0, subtotals[1].totalBalance, 0.01)
        assertEquals(1, subtotals[1].walletCount)
    }
}
