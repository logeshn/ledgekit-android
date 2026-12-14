package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class MonthlyReportPdfGeneratorTest {

    private val zone = ZoneOffset.UTC
    private val dec05 = LocalDate.of(2026, 12, 5).atTime(10, 0).toInstant(zone).toEpochMilli()
    private val dec13 = LocalDate.of(2026, 12, 13).atTime(15, 0).toInstant(zone).toEpochMilli()
    private val nov10 = LocalDate.of(2026, 11, 10).atTime(12, 0).toInstant(zone).toEpochMilli()

    @Test
    fun buildsAccurateMonthlyTotalsBreakdownAndBusinessSnapshot() {
        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "Kulfi Business", currencySymbol = "₹", initialBalance = 5_000.0, initialBalancePaise = 500_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Food", isIncome = false),
            CategoryEntity(id = 2L, name = "Salary", isIncome = true),
            CategoryEntity(id = 3L, name = "Kulfi Sales", isIncome = true)
        )
        val txs = listOf(
            TransactionEntity(id = 1, walletId = 1, categoryId = 2, title = "Monthly Salary", amount = 50_000.0, amountPaise = 5_000_000L, type = TxType.INCOME, dateMillis = dec05),
            TransactionEntity(id = 2, walletId = 1, categoryId = 1, title = "Swiggy", amount = 1_500.0, amountPaise = 150_000L, type = TxType.EXPENSE, dateMillis = dec13),
            TransactionEntity(id = 3, walletId = 2, categoryId = 3, title = "Shop Sales", amount = 4_000.0, amountPaise = 400_000L, type = TxType.INCOME, dateMillis = dec13),
            TransactionEntity(id = 4, walletId = 1, categoryId = 1, title = "Nov Expense", amount = 900.0, amountPaise = 90_000L, type = TxType.EXPENSE, dateMillis = nov10)
        )

        val report = MonthlyReportPdfGenerator.buildMonthlyReportData(
            wallets = wallets,
            categories = categories,
            transactions = txs,
            yearMonth = YearMonth.of(2026, 12),
            zoneId = zone,
            nowMillis = dec13
        )

        assertEquals("December 2026", report.monthLabel)
        assertEquals(5_400_000L, report.totalIncomePaise)
        assertEquals(150_000L, report.totalExpensePaise)
        assertEquals(5_250_000L, report.netSavingsPaise)
        assertEquals(3, report.transactionCount)
        assertEquals(1, report.categoryBreakdown.size)
        assertEquals("Food", report.categoryBreakdown.first().name)
        assertNotNull(report.businessPnl)
        assertTrue(report.businessPnl!!.revenuePaise == 400_000L)
    }
}
