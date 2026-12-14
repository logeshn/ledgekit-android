package com.ledgekit.app.data

import com.ledgekit.app.viewmodel.FinanceUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Cross-screen financial consistency suite + static regression guard.
 *
 * Uses a single rich fixture ledger containing:
 * - paid & unpaid transactions
 * - future-dated paid transaction (tomorrow)
 * - wallet-to-wallet transfer
 * - lent & borrowed transactions
 * - a row where legacy `amount` (Double) and `amountPaise` (Long) intentionally disagree
 * - month-boundary and day-boundary rows
 * - two currencies (INR primary + USD secondary)
 *
 * Asserts that Home, Calendar, Analytics/Insights, Budgets/Alerts, PDF Report, Ask LedgeKit,
 * FinanceUiState, and the Home-screen Widget all derive identical totals from [LedgerQueries].
 */
class CrossScreenCalculationConsistencyTest {

    @Test
    fun allScreensAndEnginesAgreeOnCanonicalMonthTotalsDayNetsAndAnalytics() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val currentYm = YearMonth.from(today)

        val monthStartMillis = currentYm.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val prevMonthLastMillis = monthStartMillis - 1L
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val tomorrowStartMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "Cash", currencySymbol = "₹", initialBalance = 2_000.0, initialBalancePaise = 200_000L),
            WalletEntity(id = 3L, name = "USD Travel", currencySymbol = "$", initialBalance = 500.0, initialBalancePaise = 50_000L)
        )

        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Delivery", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 20L, name = "Transport", isIncome = false),
            CategoryEntity(id = 30L, name = "Salary", isIncome = true)
        )

        val transactions = listOf(
            // 1. Paid income on 1st of current month (exact boundary: monthStartMillis) -> ₹50,000.00
            TransactionEntity(
                id = 1L, walletId = 1L, categoryId = 30L, title = "Salary",
                amount = 50_000.0, amountPaise = 5_000_000L, type = TxType.INCOME,
                dateMillis = monthStartMillis, isPaid = true
            ),
            // 2. Paid expense today -> ₹1,200.50
            TransactionEntity(
                id = 2L, walletId = 1L, categoryId = 11L, title = "Swiggy Dinner",
                amount = 1_200.50, amountPaise = 120_050L, type = TxType.EXPENSE,
                dateMillis = todayMorningMillis, isPaid = true
            ),
            // 3. Row where Double `amount` (999.0) and `amountPaise` (25_050 = ₹250.50) intentionally disagree
            TransactionEntity(
                id = 3L, walletId = 2L, categoryId = 20L, title = "Metro Pass",
                amount = 999.0, amountPaise = 25_050L, type = TxType.EXPENSE,
                dateMillis = todayMorningMillis, isPaid = true
            ),
            // 4. Unpaid expense today -> MUST NOT count anywhere except Upcoming
            TransactionEntity(
                id = 4L, walletId = 1L, categoryId = 10L, title = "Unpaid Bill",
                amount = 700.0, amountPaise = 70_000L, type = TxType.EXPENSE,
                dateMillis = todayMorningMillis, isPaid = false
            ),
            // 5. Future-dated PAID expense (tomorrow @ 00:00:00) -> MUST NOT count anywhere except Upcoming
            TransactionEntity(
                id = 5L, walletId = 1L, categoryId = 10L, title = "Future Paid",
                amount = 800.0, amountPaise = 80_000L, type = TxType.EXPENSE,
                dateMillis = tomorrowStartMillis, isPaid = true
            ),
            // 6. Transfer between INR wallets today -> MUST NOT affect income/expense/budget/day-net
            TransactionEntity(
                id = 6L, walletId = 1L, toWalletId = 2L, categoryId = 10L, title = "ATM Withdrawal",
                amount = 500.0, amountPaise = 50_000L, type = TxType.TRANSFER,
                dateMillis = todayMorningMillis, isPaid = true
            ),
            // 7. Lent today -> affects wallet balance & net worth, MUST NOT affect period/day income/expense
            TransactionEntity(
                id = 7L, walletId = 1L, categoryId = 10L, title = "Lent Friend",
                amount = 1_000.0, amountPaise = 100_000L, type = TxType.LENT,
                dateMillis = todayMorningMillis, isPaid = true
            ),
            // 8. Borrowed today -> affects wallet balance & net worth, MUST NOT affect period/day income/expense
            TransactionEntity(
                id = 8L, walletId = 2L, categoryId = 10L, title = "Borrowed Colleague",
                amount = 400.0, amountPaise = 40_000L, type = TxType.BORROWED,
                dateMillis = todayMorningMillis, isPaid = true
            ),
            // 9. Previous month last millisecond -> MUST NOT count in current calendar month
            TransactionEntity(
                id = 9L, walletId = 1L, categoryId = 10L, title = "Prev Month Edge",
                amount = 600.0, amountPaise = 60_000L, type = TxType.EXPENSE,
                dateMillis = prevMonthLastMillis, isPaid = true
            ),
            // 10. Secondary currency (USD) paid expense today -> MUST NOT pollute unscoped primary-currency totals
            TransactionEntity(
                id = 10L, walletId = 3L, categoryId = 10L, title = "USD Coffee",
                amount = 50.0, amountPaise = 5_000L, type = TxType.EXPENSE,
                dateMillis = todayMorningMillis, isPaid = true
            )
        )

        // Expected canonical current-month primary-currency totals:
        // Income  = ₹50,000.00 (5_000_000 paise)
        // Expense = ₹1,200.50 + ₹250.50 = ₹1,451.00 (145_100 paise)
        val expectedMonthIncomePaise = 5_000_000L
        val expectedMonthExpensePaise = 145_100L
        val expectedMonthIncome = Money.fromPaise(expectedMonthIncomePaise)
        val expectedMonthExpense = Money.fromPaise(expectedMonthExpensePaise)

        // 1. FinanceUiState (Home / Budgets / Analytics shared state)
        val uiState = FinanceUiState(
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            selectedWalletId = null
        )
        assertEquals(expectedMonthIncome, uiState.monthIncome, 0.0001)
        assertEquals(expectedMonthExpense, uiState.monthExpense, 0.0001)

        // 2. MonthlyReportPdfGenerator
        val pdfReport = MonthlyReportPdfGenerator.buildMonthlyReportData(
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            yearMonth = currentYm,
            zoneId = zone,
            nowMillis = nowMillis
        )
        assertEquals(expectedMonthIncomePaise, pdfReport.totalIncomePaise)
        assertEquals(expectedMonthExpensePaise, pdfReport.totalExpensePaise)

        // 3. AskLedgeKitEngine ("this month" summary + "income this month")
        val askSummary = AskLedgeKitEngine.answer(
            query = "spent this month",
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals("₹1,451 spent", askSummary.primaryValue)
        assertTrue(askSummary.details.any { it.contains("Income: ₹50,000") })

        val askIncome = AskLedgeKitEngine.answer(
            query = "income this month",
            wallets = wallets,
            categories = categories,
            transactions = transactions,
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals("₹50,000", askIncome.primaryValue)

        // 4. SpendAlertManager.calculateBudgetSpent (calendar month, all categories, unscoped)
        val allCatsMonthBudget = BudgetEntity(
            id = 1L,
            name = "Monthly Total",
            limitAmount = 5_000.0,
            limitAmountPaise = 500_000L,
            categoryId = null,
            periodDays = 30,
            walletId = null
        )
        val budgetSpent = SpendAlertManager.calculateBudgetSpent(
            budget = allCatsMonthBudget,
            transactions = transactions,
            categories = categories,
            wallets = wallets,
            nowMillis = nowMillis,
            selectedWalletId = null,
            zoneId = zone
        )
        assertEquals(expectedMonthExpense, budgetSpent, 0.0001)
        assertEquals(expectedMonthExpense, uiState.budgetSpent(allCatsMonthBudget), 0.0001)

        // 5. Home-screen Widget snapshot (LedgeKitBackgroundWorker & MainActivity)
        val widgetSnap = LedgerQueries.computeWidgetSnapshot(
            transactions = transactions,
            wallets = wallets,
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(expectedMonthExpensePaise, widgetSnap.monthSpendPaise)
        assertEquals(expectedMonthExpensePaise, widgetSnap.todaySpendPaise)
        assertEquals("₹", widgetSnap.currencySymbol)

        // 6. Home day net == Calendar day net (excluding Lent/Borrowed/Transfer/Unpaid/Future)
        val scoped = LedgerQueries.scopeTransactions(transactions, wallets, selectedWalletId = null, includeIncomingTransfers = false)
        val todayRange = LedgerQueries.day(today, zone)
        val todayTxs = scoped.filter { it.dateMillis in todayRange }
        val homeDayNetPaise = LedgerQueries.dayNetPaise(todayTxs, nowMillis, zone)
        val calendarDayIncPaise = LedgerQueries.incomePaise(todayTxs, range = null, nowMillis = nowMillis, zoneId = zone)
        val calendarDayExpPaise = LedgerQueries.expensePaise(todayTxs, range = null, nowMillis = nowMillis, zoneId = zone)
        assertEquals(calendarDayIncPaise - calendarDayExpPaise, homeDayNetPaise)
        // If today == 1st of month, Salary (₹50,000) is also today; otherwise only expenses (-₹1,451).
        val expectedTodayNet = if (today.dayOfMonth == 1) expectedMonthIncomePaise - expectedMonthExpensePaise else -expectedMonthExpensePaise
        assertEquals(expectedTodayNet, homeDayNetPaise)

        // 7. Analytics range total == sum of category tree == InsightsEngine.totalSpend
        val last30Range = LedgerQueries.rollingDays(30, nowMillis, zone)
        val analyticsRangeExpPaise = LedgerQueries.expensePaise(scoped, last30Range, nowMillis, zone)
        val categoryBreakdownSumPaise = LedgerQueries.expenseByCategoryPaise(scoped, categories, last30Range, nowMillis = nowMillis, zoneId = zone).values.sum()
        val insights30 = InsightsEngine.compute(
            transactions = scoped,
            categories = categories,
            rangeDays = 30,
            excludeFixed = false,
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(analyticsRangeExpPaise, categoryBreakdownSumPaise)
        assertEquals(Money.fromPaise(analyticsRangeExpPaise), insights30.totalSpend, 0.0001)
    }

    @Test
    fun sourceCodeAudit_noLegacyDoubleAmountSumsInCalculationFiles() {
        val candidateRoots = listOf(
            File("src/main/java/com/ledgekit/app"),
            File("app/src/main/java/com/ledgekit/app")
        )
        val sourceRoot = candidateRoots.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/java/com/ledgekit/app from ${File(".").absolutePath}")

        val auditedRelativePaths = listOf(
            "ui/screens/HomeScreen.kt",
            "ui/screens/CalendarScreen.kt",
            "ui/screens/AnalyticsScreen.kt",
            "data/InsightsEngine.kt",
            "data/SpendAlertManager.kt",
            "data/MonthlyReportPdfGenerator.kt",
            "data/AskLedgeKitEngine.kt",
            "data/LedgerQueries.kt",
            "viewmodel/FinanceViewModel.kt",
            "worker/LedgeKitBackgroundWorker.kt",
            "MainActivity.kt"
        )

        val forbiddenPattern = Regex("""sumOf\s*\{\s*it\.(?:tx\.)?amount\s*\}""")
        val violations = mutableListOf<String>()

        for (rel in auditedRelativePaths) {
            val file = File(sourceRoot, rel)
            assertTrue("Expected audited source file to exist: ${file.path}", file.isFile)
            file.readLines().forEachIndexed { idx, line ->
                if (forbiddenPattern.containsMatchIn(line)) {
                    violations.add("$rel:${idx + 1}: ${line.trim()}")
                }
            }
        }

        assertTrue(
            "Found forbidden legacy Double `sumOf { it.amount }` in calculation files:\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }
}
