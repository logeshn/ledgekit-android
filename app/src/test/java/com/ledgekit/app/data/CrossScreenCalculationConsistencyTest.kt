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
            selectedWalletId = null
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

    @Test
    fun analyticsExcludeFixedKeepsPnlCategoryTreeAndInsightsInSync() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 50_000.0, initialBalancePaise = 5_000_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Food", isIncome = false),
            CategoryEntity(id = 2L, name = "House Rent", isIncome = false),
            CategoryEntity(id = 3L, name = "Kulfi Business", isIncome = false),
            CategoryEntity(id = 4L, name = "Wholesale Stock", parentCategoryId = 3L, isIncome = false)
        )
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, title = "Lunch", amount = 500.0, amountPaise = 50_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 2L, title = "Monthly Rent", amount = 12_000.0, amountPaise = 1_200_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            TransactionEntity(id = 3L, walletId = 1L, categoryId = 4L, title = "Kulfi Moulds", amount = 3_000.0, amountPaise = 300_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis)
        )

        val scoped = LedgerQueries.scopeTransactions(txs, wallets, selectedWalletId = null, includeIncomingTransfers = false)
        val range = LedgerQueries.rollingDays(30, nowMillis, zone)

        // With excludeFixed = false: all 3 expenses count (₹15,500)
        val allExpPaise = LedgerQueries.expenseByCategoryPaise(scoped, categories, range, excludeFixed = false, nowMillis = nowMillis, zoneId = zone).values.sum()
        val allInsights = InsightsEngine.compute(scoped, categories, rangeDays = 30, excludeFixed = false, nowMillis = nowMillis, zoneId = zone)
        assertEquals(1_550_000L, allExpPaise)
        assertEquals(Money.fromPaise(allExpPaise), allInsights.totalSpend, 0.0001)

        // With excludeFixed = true: Rent and Business child category excluded -> only Food (₹500)
        val filteredExpPaise = LedgerQueries.expenseByCategoryPaise(scoped, categories, range, excludeFixed = true, nowMillis = nowMillis, zoneId = zone).values.sum()
        val filteredInsights = InsightsEngine.compute(scoped, categories, rangeDays = 30, excludeFixed = true, nowMillis = nowMillis, zoneId = zone)
        assertEquals(50_000L, filteredExpPaise)
        assertEquals(Money.fromPaise(filteredExpPaise), filteredInsights.totalSpend, 0.0001)
    }

    @Test
    fun homeLentAndBorrowedAreCurrencyScopedByDefault() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "USD Wallet", currencySymbol = "$", initialBalance = 500.0, initialBalancePaise = 50_000L)
        )
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, title = "INR Lent", amount = 1_000.0, amountPaise = 100_000L, type = TxType.LENT, dateMillis = todayMorningMillis),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 1L, title = "INR Borrowed", amount = 400.0, amountPaise = 40_000L, type = TxType.BORROWED, dateMillis = todayMorningMillis),
            TransactionEntity(id = 3L, walletId = 2L, categoryId = 1L, title = "USD Lent", amount = 250.0, amountPaise = 25_000L, type = TxType.LENT, dateMillis = todayMorningMillis),
            TransactionEntity(id = 4L, walletId = 2L, categoryId = 1L, title = "USD Borrowed", amount = 100.0, amountPaise = 10_000L, type = TxType.BORROWED, dateMillis = todayMorningMillis)
        )

        // Default unscoped (selectedWalletId == null): only INR debt rows count
        val defaultScope = LedgerQueries.scopeTransactions(txs, wallets, selectedWalletId = null, includeIncomingTransfers = false)
        assertEquals(100_000L, LedgerQueries.lentPaise(defaultScope, nowMillis = nowMillis, zoneId = zone))
        assertEquals(40_000L, LedgerQueries.borrowedPaise(defaultScope, nowMillis = nowMillis, zoneId = zone))

        // Selecting the USD wallet explicitly scopes to USD debt rows
        val usdScope = LedgerQueries.scopeTransactions(txs, wallets, selectedWalletId = 2L, includeIncomingTransfers = false)
        assertEquals(25_000L, LedgerQueries.lentPaise(usdScope, nowMillis = nowMillis, zoneId = zone))
        assertEquals(10_000L, LedgerQueries.borrowedPaise(usdScope, nowMillis = nowMillis, zoneId = zone))
    }

    @Test
    fun sqlPeriodTotalsPathMatchesInMemoryLedgerQueriesAcrossAllScopes() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val fiveDaysAgoMillis = today.minusDays(5).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val fortyDaysAgoMillis = today.minusDays(40).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val tomorrowStartMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "Cash", currencySymbol = "₹", initialBalance = 2_000.0, initialBalancePaise = 200_000L),
            WalletEntity(id = 3L, name = "USD Card", currencySymbol = "$", initialBalance = 500.0, initialBalancePaise = 50_000L)
        )
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 1L, title = "Salary", amount = 50_000.0, amountPaise = 5_000_000L, type = TxType.INCOME, dateMillis = fiveDaysAgoMillis, isPaid = true),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 1L, title = "Dinner", amount = 999.0, amountPaise = 120_050L, type = TxType.EXPENSE, dateMillis = todayMorningMillis, isPaid = true),
            TransactionEntity(id = 3L, walletId = 2L, categoryId = 1L, title = "Cash Snack", amount = 85.25, amountPaise = 0L, type = TxType.EXPENSE, dateMillis = todayMorningMillis, isPaid = true),
            TransactionEntity(id = 4L, walletId = 1L, categoryId = 1L, title = "Unpaid", amount = 700.0, amountPaise = 70_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis, isPaid = false),
            TransactionEntity(id = 5L, walletId = 1L, categoryId = 1L, title = "Future Paid", amount = 800.0, amountPaise = 80_000L, type = TxType.EXPENSE, dateMillis = tomorrowStartMillis, isPaid = true),
            TransactionEntity(id = 6L, walletId = 1L, toWalletId = 2L, categoryId = 1L, title = "Transfer", amount = 500.0, amountPaise = 50_000L, type = TxType.TRANSFER, dateMillis = todayMorningMillis, isPaid = true),
            TransactionEntity(id = 7L, walletId = 1L, categoryId = 1L, title = "Old Expense", amount = 1_500.0, amountPaise = 150_000L, type = TxType.EXPENSE, dateMillis = fortyDaysAgoMillis, isPaid = true),
            TransactionEntity(id = 8L, walletId = 3L, categoryId = 1L, title = "USD Spend", amount = 45.0, amountPaise = 4_500L, type = TxType.EXPENSE, dateMillis = todayMorningMillis, isPaid = true),
            TransactionEntity(id = 9L, walletId = 3L, categoryId = 1L, title = "USD Refund", amount = 100.0, amountPaise = 10_000L, type = TxType.INCOME, dateMillis = fiveDaysAgoMillis, isPaid = true)
        )

        // Mirrors AppDao.kt SQL CASE expression and WHERE predicates verbatim
        fun sqlPaiseExpr(tx: TransactionEntity): Long =
            if (tx.amountPaise != 0L) tx.amountPaise else kotlin.math.round(tx.amount * 100.0).toLong()

        fun sqlSum(type: String, from: Long, to: Long, walletFilter: ((Long) -> Boolean)? = null): Long =
            txs.filter { tx ->
                tx.isPaid &&
                    tx.type == type &&
                    tx.dateMillis >= from &&
                    tx.dateMillis < to &&
                    (walletFilter == null || walletFilter(tx.walletId))
            }.sumOf(::sqlPaiseExpr)

        val ranges = listOf(
            LedgerQueries.rollingDays(30, nowMillis, zone),
            LedgerQueries.allTime(nowMillis, zone),
            // Unclamped upper bound (Long.MAX_VALUE) must still clamp to end-of-today exclusive
            TimeRange(0L, Long.MAX_VALUE)
        )
        val walletScopes = listOf<Long?>(null, 1L, 2L, 3L)

        for (range in ranges) {
            for (walletId in walletScopes) {
                val (sqlIncPaise, sqlExpPaise) = FinanceRepository.computeSqlPeriodTotals(
                    fromMillis = range.startInclusive,
                    toMillis = range.endExclusive,
                    walletId = walletId,
                    nowMillis = nowMillis,
                    zoneId = zone,
                    getWallets = { wallets },
                    sumForWallet = { type, wid, from, to -> sqlSum(type, from, to) { it == wid } },
                    sumForWallets = { type, wids, from, to -> sqlSum(type, from, to) { it in wids } },
                    sumAll = { type, from, to -> sqlSum(type, from, to) }
                )

                val scoped = LedgerQueries.scopeTransactions(
                    transactions = txs,
                    wallets = wallets,
                    selectedWalletId = walletId,
                    includeIncomingTransfers = false
                )
                val memIncPaise = LedgerQueries.incomePaise(scoped, range, nowMillis, zone)
                val memExpPaise = LedgerQueries.expensePaise(scoped, range, nowMillis, zone)

                assertEquals("Income paise mismatch for range=$range walletId=$walletId", memIncPaise, sqlIncPaise)
                assertEquals("Expense paise mismatch for range=$range walletId=$walletId", memExpPaise, sqlExpPaise)
            }
        }
    }

    @Test
    fun combinedBudgetsSpentDeduplicatesOverlappingParentAndChildBudgets() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Delivery", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 20L, name = "Transport", isIncome = false)
        )
        val budgets = listOf(
            BudgetEntity(id = 1L, name = "All Food", limitAmount = 5_000.0, limitAmountPaise = 500_000L, categoryId = 10L, periodDays = 30),
            BudgetEntity(id = 2L, name = "Delivery Only", limitAmount = 2_000.0, limitAmountPaise = 200_000L, categoryId = 11L, periodDays = 30),
            BudgetEntity(id = 3L, name = "Transport", limitAmount = 1_500.0, limitAmountPaise = 150_000L, categoryId = 20L, periodDays = 30)
        )
        val txs = listOf(
            // Matches BOTH "All Food" (parent 10) AND "Delivery Only" (child 11) -> must only count ONCE (₹600)
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 11L, title = "Swiggy", amount = 600.0, amountPaise = 60_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            // Matches "Transport" -> ₹250
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 20L, title = "Auto", amount = 250.0, amountPaise = 25_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis)
        )

        assertEquals(60_000L, LedgerQueries.budgetSpentPaise(budgets[0], txs, categories, wallets, nowMillis = nowMillis, zoneId = zone))
        assertEquals(60_000L, LedgerQueries.budgetSpentPaise(budgets[1], txs, categories, wallets, nowMillis = nowMillis, zoneId = zone))
        assertEquals(25_000L, LedgerQueries.budgetSpentPaise(budgets[2], txs, categories, wallets, nowMillis = nowMillis, zoneId = zone))

        val combinedPaise = LedgerQueries.combinedBudgetsSpentPaise(budgets, txs, categories, wallets, nowMillis = nowMillis, zoneId = zone)
        assertEquals(85_000L, combinedPaise)
    }

    @Test
    fun budgetRolloverEngineMatchesLedgerQueriesForFutureRowsCurrencyAndNestedSubcategories() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val currentYm = YearMonth.from(today)
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val tomorrowMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "USD Card", currencySymbol = "$", initialBalance = 500.0, initialBalancePaise = 50_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Delivery", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 12L, name = "Late Night", parentCategoryId = 11L, isIncome = false)
        )
        val budget = BudgetEntity(
            id = 1L,
            name = "Food Monthly",
            limitAmount = 5_000.0,
            limitAmountPaise = 500_000L,
            categoryId = 10L,
            periodDays = 30,
            walletId = null
        )
        val txs = listOf(
            // Grandchild category expense today (INR) -> MUST count
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 12L, title = "Swiggy Late", amount = 450.0, amountPaise = 45_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            // Future-dated paid expense tomorrow -> MUST NOT count
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 10L, title = "Future Meal", amount = 900.0, amountPaise = 90_000L, type = TxType.EXPENSE, dateMillis = tomorrowMillis),
            // Foreign currency expense today -> MUST NOT pollute primary-currency unscoped budget
            TransactionEntity(id = 3L, walletId = 2L, categoryId = 10L, title = "USD Burger", amount = 25.0, amountPaise = 2_500L, type = TxType.EXPENSE, dateMillis = todayMorningMillis)
        )

        val rollover = BudgetRolloverEngine.compute(
            budget = budget,
            categories = categories,
            transactions = txs,
            rolloverEnabled = false,
            currentMonth = currentYm,
            zoneId = zone,
            wallets = wallets,
            selectedWalletId = null,
            nowMillis = nowMillis
        )
        val canonicalSpent = LedgerQueries.budgetSpentPaise(
            budget = budget,
            transactions = txs,
            categories = categories,
            wallets = wallets,
            selectedWalletId = null,
            nowMillis = nowMillis,
            zoneId = zone
        )
        assertEquals(45_000L, canonicalSpent)
        assertEquals(canonicalSpent, rollover.currentMonthSpentPaise)
    }

    @Test
    fun businessPnLNetWorthAndAskLedgeKitEnforceFutureCutoffCurrencyAndTxTypeSafety() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L
        val tomorrowMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Kulfi Business", currencySymbol = "₹", initialBalance = 10_000.0, initialBalancePaise = 1_000_000L),
            WalletEntity(id = 2L, name = "Credit Card", currencySymbol = "₹", initialBalance = 500.0, initialBalancePaise = 50_000L),
            WalletEntity(id = 3L, name = "USD Business", currencySymbol = "$", initialBalance = 200.0, initialBalancePaise = 20_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 1L, name = "Food", isIncome = false),
            CategoryEntity(id = 2L, name = "Delivery", parentCategoryId = 1L, isIncome = false),
            CategoryEntity(id = 3L, name = "Sales", isIncome = true)
        )
        val txs = listOf(
            // Business sales today (INR)
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 3L, title = "Kulfi Sales", amount = 2_000.0, amountPaise = 200_000L, type = TxType.INCOME, dateMillis = todayMorningMillis),
            // Future-dated business sales tomorrow -> MUST NOT count in Business Monthly P&L
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 3L, title = "Future Catering", amount = 5_000.0, amountPaise = 500_000L, type = TxType.INCOME, dateMillis = tomorrowMillis),
            // USD business sales -> MUST NOT mix raw into INR Business P&L or unscoped Net Worth
            TransactionEntity(id = 3L, walletId = 3L, categoryId = 3L, title = "USD Export", amount = 100.0, amountPaise = 10_000L, type = TxType.INCOME, dateMillis = todayMorningMillis),
            // Expense + Income both mentioning "Swiggy" -> Ask LedgeKit expense search MUST NOT add income
            TransactionEntity(id = 4L, walletId = 1L, categoryId = 2L, title = "Swiggy Order", amount = 300.0, amountPaise = 30_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            TransactionEntity(id = 5L, walletId = 1L, categoryId = 3L, title = "Swiggy Cashback", amount = 100.0, amountPaise = 10_000L, type = TxType.INCOME, dateMillis = todayMorningMillis)
        )

        val pnl = BusinessFinanceEngine.computeMonthlyPnL(wallets, categories, txs, nowMillis = nowMillis, zoneId = zone)
        assertEquals(210_000L, pnl.revenuePaise) // ₹2,000 + ₹100 cashback (excludes future ₹5,000 and USD $100)

        // Net Worth without displayCurrencyCode restricts to primary currency (INR) and keeps positive Credit Card as asset
        val nw = NetWorthEngine.compute(wallets, txs, nowMillis = nowMillis, zoneId = zone, displayCurrencyCode = null)
        // Kulfi Business: 10,000 + 2,000 - 300 + 100 = 11,800; Credit Card: +500 (asset) -> Net Worth = 12,300
        assertEquals(1_230_000L, nw.netWorthPaise)
        assertEquals(0L, nw.totalLiabilitiesPaise)

        // Ask LedgeKit keyword search ("Swiggy") counts ONLY the ₹300 expense, not the ₹100 cashback income
        val swiggyAns = AskLedgeKitEngine.answer("Swiggy", wallets, categories, txs, nowMillis = nowMillis, zoneId = zone)
        assertEquals("₹300", swiggyAns.primaryValue)

        // Ask LedgeKit category breakdown groups Delivery under parent Food (matching Analytics & PDF)
        val breakdownAns = AskLedgeKitEngine.answer("Category breakdown this month", wallets, categories, txs, nowMillis = nowMillis, zoneId = zone)
        assertTrue(breakdownAns.details.any { it.startsWith("Food:") })

        // InsightsEngine with currentCalendarMonth rangeOverride matches LedgerQueries.expensePaise
        val scoped = LedgerQueries.scopeTransactions(txs, wallets, selectedWalletId = null, includeIncomingTransfers = false)
        val monthRange = LedgerQueries.currentCalendarMonth(nowMillis, zone)
        val thisMonthInsights = InsightsEngine.compute(
            transactions = scoped,
            categories = categories,
            rangeDays = null,
            excludeFixed = false,
            nowMillis = nowMillis,
            zoneId = zone,
            rangeOverride = monthRange
        )
        assertEquals(Money.fromPaise(LedgerQueries.expensePaise(scoped, monthRange, nowMillis, zone)), thisMonthInsights.totalSpend, 0.0001)
    }

    @Test
    fun spendAlertManagerHonorsBudgetRolloverAndWalletCurrencySymbol() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val prevMonthMidMillis = YearMonth.from(today).minusMonths(1).atDay(10).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(
            WalletEntity(id = 1L, name = "Main Bank", currencySymbol = "₹", initialBalance = 50_000.0, initialBalancePaise = 5_000_000L),
            WalletEntity(id = 2L, name = "USD Travel", currencySymbol = "$", initialBalance = 2_000.0, initialBalancePaise = 200_000L)
        )
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 20L, name = "Travel", isIncome = false)
        )
        val budgets = listOf(
            // ₹10,000/mo budget; ₹8,000 spent last month -> ₹2,000 rollover (effective ₹12,000)
            BudgetEntity(id = 1L, name = "Food", limitAmount = 10_000.0, limitAmountPaise = 1_000_000L, categoryId = 10L, periodDays = 30, walletId = 1L),
            // $100/mo USD-scoped budget
            BudgetEntity(id = 2L, name = "Trip", limitAmount = 100.0, limitAmountPaise = 10_000L, categoryId = 20L, periodDays = 30, walletId = 2L)
        )
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 10L, title = "Last Month Food", amount = 8_000.0, amountPaise = 800_000L, type = TxType.EXPENSE, dateMillis = prevMonthMidMillis),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 10L, title = "This Month Food", amount = 10_500.0, amountPaise = 1_050_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis),
            TransactionEntity(id = 3L, walletId = 2L, categoryId = 20L, title = "Hotel", amount = 110.0, amountPaise = 11_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis)
        )

        // Without rollover: Food is 105% (CRITICAL); Trip is 110% formatted in USD ($)
        val alertsNoRollover = SpendAlertManager.evaluateAlerts(txs, budgets, categories, wallets, nowMillis = nowMillis, rolloverEnabled = false)
        val foodNoRollover = alertsNoRollover.first { it.id.contains("_1") }
        assertEquals(SpendAlertSeverity.CRITICAL, foodNoRollover.severity)
        val tripAlert = alertsNoRollover.first { it.id.contains("_2") }
        assertTrue("Expected USD symbol in Trip alert: ${tripAlert.message}", tripAlert.message.contains("$"))
        assertTrue("Expected no INR symbol in Trip alert: ${tripAlert.message}", !tripAlert.message.contains("₹"))

        // With rollover: Food effective limit is ₹12,000 -> ₹10,500 is 88% (WARNING, not CRITICAL)
        val alertsWithRollover = SpendAlertManager.evaluateAlerts(txs, budgets, categories, wallets, nowMillis = nowMillis, rolloverEnabled = true)
        val foodWithRollover = alertsWithRollover.first { it.id.contains("_1") }
        assertEquals(SpendAlertSeverity.WARNING, foodWithRollover.severity)
    }

    @Test
    fun splitBillsStoreTrimsMemberNamesConsistentlyAcrossExpensesAndSettlements() {
        val group = SplitGroup(
            name = "Weekend Trip",
            members = listOf("You", "Alice"),
            expenses = listOf(
                SplitExpenseItem(
                    title = "Dinner",
                    amount = 1_000.0,
                    paidBy = " You ",
                    splitAmong = listOf("You ", " Alice")
                )
            ),
            settlements = listOf(
                SplitSettlementRecord(
                    fromMember = " Alice ",
                    toMember = " You",
                    amount = 200.0
                )
            )
        )
        val summary = SplitBillsStore.computeSummary(group)
        val you = summary.memberBalances.first { it.name == "You" }
        val alice = summary.memberBalances.first { it.name == "Alice" }
        assertEquals(1_000.0, you.totalPaid, 0.01)
        assertEquals(500.0, you.totalShare, 0.01)
        assertEquals(300.0, you.netBalance, 0.01)
        assertEquals(-300.0, alice.netBalance, 0.01)
    }

    @Test
    fun dedupeOverlappingBudgetsEliminatesSubsumedChildAndWalletBudgets() {
        val categories = listOf(
            CategoryEntity(id = 10L, name = "Food", isIncome = false),
            CategoryEntity(id = 11L, name = "Dining", parentCategoryId = 10L, isIncome = false),
            CategoryEntity(id = 12L, name = "Fine Dining", parentCategoryId = 11L, isIncome = false),
            CategoryEntity(id = 20L, name = "Transport", isIncome = false)
        )
        val foodParent = BudgetEntity(id = 1L, name = "Food", limitAmount = 5_000.0, limitAmountPaise = 500_000L, categoryId = 10L, walletId = null)
        val foodGrandchild = BudgetEntity(id = 2L, name = "Fine Dining", limitAmount = 2_000.0, limitAmountPaise = 200_000L, categoryId = 12L, walletId = null)
        val foodWalletSpecific = BudgetEntity(id = 3L, name = "Food Bank", limitAmount = 3_000.0, limitAmountPaise = 300_000L, categoryId = 10L, walletId = 1L)
        val transport = BudgetEntity(id = 4L, name = "Transport", limitAmount = 1_500.0, limitAmountPaise = 150_000L, categoryId = 20L, walletId = null)

        // Food subsumes Fine Dining (grandchild) and Food Bank (wallet-specific); Transport stays disjoint -> total limit = ₹6,500
        val dedupedCategory = LedgerQueries.dedupeOverlappingBudgets(
            listOf(foodParent, foodGrandchild, foodWalletSpecific, transport),
            categories
        )
        assertEquals(setOf(1L, 4L), dedupedCategory.map { it.id }.toSet())
        assertEquals(650_000L, dedupedCategory.sumOf { it.effectiveLimitAmountPaise })

        // Global overall budget subsumes both wallet-specific overall and category budgets
        val globalOverall = BudgetEntity(id = 10L, name = "All", limitAmount = 20_000.0, limitAmountPaise = 2_000_000L, categoryId = null, walletId = null)
        val walletOverall = BudgetEntity(id = 11L, name = "Cash All", limitAmount = 5_000.0, limitAmountPaise = 500_000L, categoryId = null, walletId = 2L)
        val dedupedGlobal = LedgerQueries.dedupeOverlappingBudgets(
            listOf(globalOverall, walletOverall, foodParent),
            categories
        )
        assertEquals(listOf(10L), dedupedGlobal.map { it.id })
    }

    @Test
    fun budgetRolloverFlagFlipUpdatesMonthlyLimitWhileLeavingWeeklyBudgetUnchanged() {
        val zone = ZoneId.systemDefault()
        val nowMillis = System.currentTimeMillis()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val prevMonthMidMillis = YearMonth.from(today).minusMonths(1).atDay(10).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayMorningMillis = today.atStartOfDay(zone).toInstant().toEpochMilli() + 60_000L

        val wallets = listOf(WalletEntity(id = 1L, name = "Bank", currencySymbol = "₹", initialBalance = 50_000.0, initialBalancePaise = 5_000_000L))
        val categories = listOf(CategoryEntity(id = 10L, name = "Food", isIncome = false))
        val monthly = BudgetEntity(id = 1L, name = "Monthly Food", limitAmount = 10_000.0, limitAmountPaise = 1_000_000L, categoryId = 10L, periodDays = 30)
        val weekly = BudgetEntity(id = 2L, name = "Weekly Food", limitAmount = 2_000.0, limitAmountPaise = 200_000L, categoryId = 10L, periodDays = 7)
        val txs = listOf(
            TransactionEntity(id = 1L, walletId = 1L, categoryId = 10L, title = "Last mo", amount = 7_000.0, amountPaise = 700_000L, type = TxType.EXPENSE, dateMillis = prevMonthMidMillis),
            TransactionEntity(id = 2L, walletId = 1L, categoryId = 10L, title = "Today", amount = 1_500.0, amountPaise = 150_000L, type = TxType.EXPENSE, dateMillis = todayMorningMillis)
        )

        val monthlyOff = BudgetRolloverEngine.compute(monthly, categories, txs, rolloverEnabled = false, wallets = wallets, nowMillis = nowMillis, zoneId = zone)
        val monthlyOn = BudgetRolloverEngine.compute(monthly, categories, txs, rolloverEnabled = true, wallets = wallets, nowMillis = nowMillis, zoneId = zone)
        assertEquals(1_000_000L, monthlyOff.effectiveLimitPaise)
        assertEquals(1_300_000L, monthlyOn.effectiveLimitPaise) // +₹3,000 rollover

        // Weekly (7-day) budget ignores rollover even when flag is ON
        val weeklyOn = BudgetRolloverEngine.compute(weekly, categories, txs, rolloverEnabled = true, wallets = wallets, nowMillis = nowMillis, zoneId = zone)
        assertEquals(200_000L, weeklyOn.effectiveLimitPaise)
        assertEquals(0L, weeklyOn.rolloverPaise)
    }
}
