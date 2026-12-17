package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class CashewFeaturesTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    private fun millisOf(year: Int, month: Int, day: Int): Long =
        LocalDate.of(year, month, day).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun `LoanDebtEngine groups Cashew loan markers and settles cleanly`() {
        val txs = listOf(
            TransactionEntity(
                id = 1, walletId = 1, categoryId = 1,
                title = "Sent to Raghu", note = "[Loan: Raghu - Lent]",
                amount = 1000.0, amountPaise = 100_000L, type = TxType.LENT,
                dateMillis = millisOf(2026, 12, 1)
            ),
            TransactionEntity(
                id = 2, walletId = 1, categoryId = 1,
                title = "Raghu partial return", note = "[Loan: Raghu]",
                amount = 400.0, amountPaise = 40_000L, type = TxType.BORROWED,
                dateMillis = millisOf(2026, 12, 5)
            ),
            TransactionEntity(
                id = 3, walletId = 1, categoryId = 1,
                title = "Kesav", note = "[Loan: Kesav - Debt]",
                amount = 500.0, amountPaise = 50_000L, type = TxType.BORROWED,
                dateMillis = millisOf(2026, 12, 6)
            )
        )

        val overview = LoanDebtEngine.compute(txs)
        assertEquals(60_000L, overview.totalTheyOweYouPaise)
        assertEquals(50_000L, overview.totalYouOweThemPaise)
        assertEquals(2, overview.activeCount)
        assertEquals(0, overview.settledCount)

        val raghu = overview.people.first { it.displayName == "Raghu" }
        assertTrue(raghu.theyOweYou)
        assertEquals(60_000L, raghu.netBalancePaise)

        val settlement = LoanDebtEngine.buildSettlementTransaction(
            summary = raghu,
            repaymentPaise = 60_000L,
            walletId = 1L,
            categoryId = 1L,
            nowMillis = millisOf(2026, 12, 10)
        )
        assertTrue(BudgetEnhancementsStore.isExcludedFromBudget(settlement))
        val after = LoanDebtEngine.compute(txs + settlement)
        val raghuAfter = after.people.first { it.displayName == "Raghu" }
        assertTrue(raghuAfter.isSettled)
        assertEquals(0L, raghuAfter.netBalancePaise)
        assertEquals(1, after.settledCount)
    }

    @Test
    fun `nobudget tag excludes transaction from BudgetRolloverEngine and LedgerQueries`() {
        val wallet = WalletEntity(id = 1, name = "Main", currencySymbol = "₹")
        val cat = CategoryEntity(id = 10, name = "Food")
        val budget = BudgetEntity(id = 1, name = "Monthly", limitAmount = 5000.0, limitAmountPaise = 500_000L)
        val month = YearMonth.of(2026, 12)
        val now = millisOf(2026, 12, 15)

        val normalTx = TransactionEntity(
            id = 1, walletId = 1, categoryId = 10, title = "Lunch", note = "#swiggy",
            amount = 200.0, amountPaise = 20_000L, type = TxType.EXPENSE, dateMillis = millisOf(2026, 12, 10)
        )
        val excludedTx = TransactionEntity(
            id = 2, walletId = 1, categoryId = 10, title = "Reimbursable Dinner",
            note = BudgetEnhancementsStore.setBudgetExcluded("Team dinner", excluded = true),
            amount = 1500.0, amountPaise = 150_000L, type = TxType.EXPENSE, dateMillis = millisOf(2026, 12, 11)
        )

        assertTrue(BudgetEnhancementsStore.isExcludedFromBudget(excludedTx))
        assertFalse(BudgetEnhancementsStore.isExcludedFromBudget(normalTx))

        val rollover = BudgetRolloverEngine.compute(
            budget = budget,
            categories = listOf(cat),
            transactions = listOf(normalTx, excludedTx),
            rolloverEnabled = false,
            currentMonth = month,
            zoneId = zone,
            wallets = listOf(wallet),
            nowMillis = now
        )
        assertEquals(20_000L, rollover.currentMonthSpentPaise)

        val directSpent = LedgerQueries.budgetSpentPaise(
            budget = budget,
            transactions = listOf(normalTx, excludedTx),
            categories = listOf(cat),
            wallets = listOf(wallet),
            nowMillis = now,
            zoneId = zone
        )
        assertEquals(20_000L, directSpent)
    }

    @Test
    fun `AnalyticsComparisonEngine computes heatmap, MoM deltas, and tag spend`() {
        val food = CategoryEntity(id = 1, name = "Food")
        val snacks = CategoryEntity(id = 2, name = "Snacks", parentCategoryId = 1)
        val txs = listOf(
            TransactionEntity(
                id = 1, walletId = 1, categoryId = 2, title = "Tea", note = "#swiggy #online_order",
                amount = 100.0, amountPaise = 10_000L, type = TxType.EXPENSE, dateMillis = millisOf(2026, 12, 2)
            ),
            TransactionEntity(
                id = 2, walletId = 1, categoryId = 2, title = "Cake", note = "#swiggy #nobudget",
                amount = 300.0, amountPaise = 30_000L, type = TxType.EXPENSE, dateMillis = millisOf(2026, 12, 5)
            ),
            TransactionEntity(
                id = 3, walletId = 1, categoryId = 2, title = "Prev Tea", note = "",
                amount = 200.0, amountPaise = 20_000L, type = TxType.EXPENSE, dateMillis = millisOf(2026, 11, 10)
            )
        )

        val heatmap = AnalyticsComparisonEngine.computeMonthlyHeatmap(txs, YearMonth.of(2026, 12), zone)
        assertEquals(40_000L, heatmap.totalSpentPaise)
        assertEquals(30_000L, heatmap.maxDaySpentPaise)
        assertEquals(2, heatmap.activeDays)
        assertEquals(20_000L, heatmap.averageActiveDayPaise)

        val momParent = AnalyticsComparisonEngine.computeMonthOverMonthDeltas(
            transactions = txs,
            categories = listOf(food, snacks),
            currentMonth = YearMonth.of(2026, 12),
            includeSubcategories = false,
            zoneId = zone
        )
        assertEquals(1, momParent.size)
        assertEquals("Food", momParent.first().name)
        assertEquals(20_000L, momParent.first().deltaPaise)
        assertEquals(100.0, momParent.first().deltaPercent ?: 0.0, 0.01)

        val tagSpend = AnalyticsComparisonEngine.computeTagSpendBreakdown(txs)
        assertTrue(tagSpend.none { it.tag == "nobudget" })
        assertEquals("swiggy", tagSpend.first().tag)
        assertEquals(40_000L, tagSpend.first().totalPaise)
    }

    @Test
    fun `UpiNotificationCaptureStore parses UPI alerts and ignores OTPs`() {
        val gpay = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.nbu.paisa.user",
            title = "Paid ₹249.50 to Swiggy",
            body = "UPI Ref 435123456789 debited from HDFC",
            timestampMillis = millisOf(2026, 12, 17)
        )
        assertNotNull(gpay)
        assertEquals(24_950L, gpay?.amountPaise)
        assertEquals(TxType.EXPENSE, gpay?.txType)
        assertEquals("435123456789", gpay?.referenceId)

        val otp = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.google.android.apps.messaging",
            title = "HDFC Bank",
            body = "OTP 482910 for Rs. 500 transaction. Do not share."
        )
        assertNull(otp)

        val credit = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = "com.phonepe.app",
            title = "Received ₹1,200 from Raghu",
            body = "Credited to your bank account"
        )
        assertNotNull(credit)
        assertEquals(120_000L, credit?.amountPaise)
        assertEquals(TxType.INCOME, credit?.txType)
    }
}
