package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class LedgeKitIntelligenceEnginesTest {

    private val zone = ZoneOffset.UTC
    private val dec13 = LocalDate.of(2026, 12, 13).atTime(12, 0).toInstant(zone).toEpochMilli()
    private val dec05 = LocalDate.of(2026, 12, 5).atTime(10, 0).toInstant(zone).toEpochMilli()
    private val nov10 = LocalDate.of(2026, 11, 10).atTime(10, 0).toInstant(zone).toEpochMilli()

    private val wallets = listOf(
        WalletEntity(id = 1L, name = "Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
        WalletEntity(id = 2L, name = "Kulfi Business", currencySymbol = "₹", initialBalance = 5_000.0, initialBalancePaise = 500_000L),
        WalletEntity(id = 3L, name = "Credit Card", currencySymbol = "₹", initialBalance = 0.0, initialBalancePaise = 0L)
    )

    private val categories = listOf(
        CategoryEntity(id = 1L, name = "Food", isIncome = false),
        CategoryEntity(id = 2L, name = "Daily Sales", isIncome = true),
        CategoryEntity(id = 3L, name = "Wholesale Stock", isIncome = false),
        CategoryEntity(id = 4L, name = "Shop Rent", isIncome = false)
    )

    @Test
    fun netWorthSeparatesAssetsLiabilitiesAndDebtsInExactPaise() {
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Dinner", amount = 500.0, amountPaise = 50_000L, type = TxType.EXPENSE, dateMillis = dec05),
            TransactionEntity(id = 2, walletId = 3, categoryId = 1, title = "Card Spend", amount = 2_000.0, amountPaise = 200_000L, type = TxType.EXPENSE, dateMillis = dec05),
            TransactionEntity(id = 3, walletId = 1, categoryId = 1, title = "Lent Sam", amount = 1_500.0, amountPaise = 150_000L, type = TxType.LENT, dateMillis = dec05),
            TransactionEntity(id = 4, walletId = 1, categoryId = 1, title = "Borrowed Raj", amount = 1_000.0, amountPaise = 100_000L, type = TxType.BORROWED, dateMillis = dec05)
        )
        val nw = NetWorthEngine.compute(wallets, txs, nowMillis = dec13, zoneId = zone)
        // Bank: 10000 - 500 - 1500 + 1000 = 9000; Business: 5000; Lent receivable: 1500 -> Assets = 15500
        // Credit Card: -2000 (liability 2000); Borrowed payable: 1000 -> Liabilities = 3000
        // Net worth = 12500 (1,250,000 paise)
        assertEquals(1_550_000L, nw.totalAssetsPaise)
        assertEquals(300_000L, nw.totalLiabilitiesPaise)
        assertEquals(1_250_000L, nw.netWorthPaise)
    }

    @Test
    fun businessFinanceComputesDailyClosingAndMonthlyPnL() {
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 2, categoryId = 2, title = "Kulfi Sales", amount = 4_000.0, amountPaise = 400_000L, type = TxType.INCOME, dateMillis = dec13),
            TransactionEntity(id = 2, walletId = 2, categoryId = 3, title = "Wholesale Stock", amount = 1_500.0, amountPaise = 150_000L, type = TxType.EXPENSE, dateMillis = dec13),
            TransactionEntity(id = 3, walletId = 2, categoryId = 4, title = "Shop Electricity", amount = 500.0, amountPaise = 50_000L, type = TxType.EXPENSE, dateMillis = dec05),
            TransactionEntity(id = 4, walletId = 2, categoryId = 2, title = "Nov Sales", amount = 3_000.0, amountPaise = 300_000L, type = TxType.INCOME, dateMillis = nov10)
        )
        val daily = BusinessFinanceEngine.computeDailyClosing(wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertEquals(400_000L, daily.salesPaise)
        assertEquals(150_000L, daily.expensesPaise)
        assertEquals(250_000L, daily.netProfitPaise)

        val pnl = BusinessFinanceEngine.computeMonthlyPnL(wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertEquals(400_000L, pnl.revenuePaise)
        assertEquals(150_000L, pnl.cogsPaise)
        assertEquals(50_000L, pnl.operatingExpensePaise)
        assertEquals(250_000L, pnl.grossProfitPaise)
        assertEquals(200_000L, pnl.netProfitPaise)
        assertEquals(300_000L, pnl.prevMonthNetProfitPaise)
        assertEquals(50.0, pnl.marginPercent, 0.01)
    }

    @Test
    fun askLedgeKitAnswersCategorySpendComparisonAndForecastLocally() {
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Swiggy", amount = 800.0, amountPaise = 80_000L, type = TxType.EXPENSE, dateMillis = dec05),
            TransactionEntity(id = 2, walletId = 1, categoryId = 1, title = "Zomato", amount = 500.0, amountPaise = 50_000L, type = TxType.EXPENSE, dateMillis = dec13),
            TransactionEntity(id = 3, walletId = 1, categoryId = 1, title = "Nov Food", amount = 400.0, amountPaise = 40_000L, type = TxType.EXPENSE, dateMillis = nov10)
        )

        val foodAns = AskLedgeKitEngine.answer("How much did I spend on food this month?", wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertEquals("₹1,300", foodAns.primaryValue)
        assertEquals(2, foodAns.matchingTransactions.size)

        val spikeAns = AskLedgeKitEngine.answer("Which category increased compared to last month?", wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertTrue(spikeAns.primaryValue.contains("Food"))
        assertTrue(spikeAns.primaryValue.contains("₹900"))

        val forecastAns = AskLedgeKitEngine.answer("Forecast my spending for this month", wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertTrue(forecastAns.primaryValue.startsWith("₹"))
        assertTrue(forecastAns.details.any { it.contains("Daily burn rate") })
    }

    @Test
    fun askLedgeKitHandlesLastYearMerchantSearchAndTopMerchants() {
        val lastYearDate = LocalDate.of(2025, 8, 15).atTime(12, 0).toInstant(zone).toEpochMilli()
        val catsWithGeneric = categories + CategoryEntity(id = 99L, name = "Expense", isIncome = false)
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Swiggy", amount = 800.0, amountPaise = 80_000L, type = TxType.EXPENSE, dateMillis = dec05),
            TransactionEntity(id = 2, walletId = 1, categoryId = 1, title = "Swiggy", amount = 450.0, amountPaise = 45_000L, type = TxType.EXPENSE, dateMillis = dec13),
            TransactionEntity(id = 3, walletId = 1, categoryId = 1, title = "Annual Insurance", amount = 12_000.0, amountPaise = 1_200_000L, type = TxType.EXPENSE, dateMillis = lastYearDate)
        )

        val lastYearAns = AskLedgeKitEngine.answer("last year expense?", wallets, catsWithGeneric, txs, nowMillis = dec13, zoneId = zone)
        assertTrue(lastYearAns.headline.contains("Last Year (2025)"))
        assertEquals("₹12,000 spent", lastYearAns.primaryValue)

        val swiggyAns = AskLedgeKitEngine.answer("Swiggy", wallets, catsWithGeneric, txs, nowMillis = dec13, zoneId = zone)
        assertEquals("₹1,250", swiggyAns.primaryValue)
        assertEquals(2, swiggyAns.matchingTransactions.size)

        val topMerchants = AskLedgeKitEngine.answer("top merchants this month", wallets, catsWithGeneric, txs, nowMillis = dec13, zoneId = zone)
        assertTrue(topMerchants.primaryValue.contains("Swiggy"))
        assertTrue(topMerchants.primaryValue.contains("₹1,250"))
    }

    @Test
    fun askLedgeKitHandlesUnrecognizedWordsAndGreetingsGracefully() {
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 1, title = "Swiggy", amount = 800.0, amountPaise = 80_000L, type = TxType.EXPENSE, dateMillis = dec05)
        )

        val unknownAns = AskLedgeKitEngine.answer("poda", wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertEquals("0 results", unknownAns.primaryValue)
        assertTrue(unknownAns.headline.contains("No matches"))
        assertTrue(unknownAns.matchingTransactions.isEmpty())

        val hiAns = AskLedgeKitEngine.answer("hi", wallets, categories, txs, nowMillis = dec13, zoneId = zone)
        assertTrue(hiAns.headline.contains("Hi"))
        assertTrue(hiAns.details.isNotEmpty())
    }
}
