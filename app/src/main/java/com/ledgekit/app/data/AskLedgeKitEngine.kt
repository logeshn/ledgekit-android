package com.ledgekit.app.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

data class AskLedgeKitAnswer(
    val headline: String,
    val primaryValue: String,
    val details: List<String>,
    val matchingTransactions: List<TransactionEntity> = emptyList()
)

/**
 * 100% on-device natural-language financial query engine ("Ask LedgeKit").
 * Answers personal and business questions directly from local Room state with
 * zero cloud calls and exact integer-paise arithmetic.
 */
object AskLedgeKitEngine {

    val SUGGESTED_PROMPTS: List<String> = listOf(
        "Spend today",
        "Last year expenses",
        "What is my net worth?",
        "Top merchants this month",
        "Category breakdown this month",
        "Which category increased compared to last month?",
        "Monthly business P&L",
        "Forecast my spending for this month"
    )

    private data class PeriodWindow(
        val label: String,
        val startMillis: Long,
        val endMillis: Long,
        val wasExplicit: Boolean
    )

    private val MONTH_ALIASES: Map<String, Month> = mapOf(
        "jan" to Month.JANUARY, "january" to Month.JANUARY,
        "feb" to Month.FEBRUARY, "february" to Month.FEBRUARY,
        "mar" to Month.MARCH, "march" to Month.MARCH,
        "apr" to Month.APRIL, "april" to Month.APRIL,
        "may" to Month.MAY,
        "jun" to Month.JUNE, "june" to Month.JUNE,
        "jul" to Month.JULY, "july" to Month.JULY,
        "aug" to Month.AUGUST, "august" to Month.AUGUST,
        "sep" to Month.SEPTEMBER, "sept" to Month.SEPTEMBER, "september" to Month.SEPTEMBER,
        "oct" to Month.OCTOBER, "october" to Month.OCTOBER,
        "nov" to Month.NOVEMBER, "november" to Month.NOVEMBER,
        "dec" to Month.DECEMBER, "december" to Month.DECEMBER
    )

    private val GENERIC_CATEGORY_STOPWORDS = setOf(
        "expense", "expenses", "spend", "spent", "spending",
        "income", "incomes", "earned", "earning", "earnings",
        "money", "total", "summary", "transaction", "transactions", "payment", "payments"
    )

    private val QUERY_STOPWORDS = setOf(
        "how", "much", "did", "i", "my", "the", "a", "an", "on", "in", "at", "for", "of", "to", "from",
        "what", "is", "was", "were", "are", "show", "me", "give", "list", "all", "total", "summary",
        "spend", "spent", "spending", "expense", "expenses", "paid", "pay", "cost", "income", "earned",
        "today", "yesterday", "week", "month", "year", "this", "last", "previous", "past", "days", "day",
        "time", "overall", "ever", "lifetime", "vs", "compared", "with", "about", "by", "and", "or",
        "jan", "january", "feb", "february", "mar", "march", "apr", "april", "may", "jun", "june",
        "jul", "july", "aug", "august", "sep", "sept", "september", "oct", "october", "nov", "november",
        "dec", "december"
    )

    private fun resolvePeriod(q: String, today: LocalDate, zoneId: ZoneId): PeriodWindow {
        fun startOf(d: LocalDate): Long = d.atStartOfDay(zoneId).toInstant().toEpochMilli()

        val currentYm = YearMonth.from(today)
        val prevYm = currentYm.minusMonths(1)

        // All time / overall
        if (q.contains("all time") || q.contains("all-time") || q.contains("overall") || q.contains("lifetime") || q.contains("ever")) {
            return PeriodWindow("All Time", 0L, Long.MAX_VALUE, true)
        }

        // Today / yesterday
        if (q.contains("yesterday")) {
            val y = today.minusDays(1)
            return PeriodWindow("Yesterday", startOf(y), startOf(today), true)
        }
        if (q.contains("today")) {
            return PeriodWindow("Today", startOf(today), startOf(today.plusDays(1)), true)
        }

        // Last N days (e.g. "last 7 days", "past 30 days")
        val lastNDaysMatch = Regex("""(?:last|past)\s+(\d{1,3})\s+days?""").find(q)
        if (lastNDaysMatch != null) {
            val days = lastNDaysMatch.groupValues[1].toLongOrNull()?.coerceIn(1L, 365L) ?: 7L
            val start = today.minusDays(days - 1L)
            return PeriodWindow("Last $days Days", startOf(start), startOf(today.plusDays(1)), true)
        }

        // This week / last week
        if (q.contains("last week") || q.contains("previous week")) {
            val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val lastMonday = thisMonday.minusWeeks(1)
            return PeriodWindow("Last Week", startOf(lastMonday), startOf(thisMonday), true)
        }
        if (q.contains("this week")) {
            val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return PeriodWindow("This Week", startOf(thisMonday), startOf(today.plusDays(1)), true)
        }

        // Last year / this year
        if (q.contains("last year") || q.contains("previous year")) {
            val yr = today.year - 1
            return PeriodWindow("Last Year ($yr)", startOf(LocalDate.of(yr, 1, 1)), startOf(LocalDate.of(yr + 1, 1, 1)), true)
        }
        if (q.contains("this year") || q.contains("ytd")) {
            val yr = today.year
            return PeriodWindow("This Year ($yr)", startOf(LocalDate.of(yr, 1, 1)), startOf(LocalDate.of(yr + 1, 1, 1)), true)
        }

        // Explicit month name (optional explicit year, e.g. "nov 2025" or "october")
        val explicitYear = Regex("""\b(20\d{2})\b""").find(q)?.groupValues?.get(1)?.toIntOrNull()
        val matchedMonth = MONTH_ALIASES.entries.firstOrNull { (alias, _) ->
            Regex("""\b${Regex.escape(alias)}\b""").containsMatchIn(q)
        }?.value
        if (matchedMonth != null) {
            val year = explicitYear ?: if (matchedMonth.value > today.monthValue) today.year - 1 else today.year
            val ym = YearMonth.of(year, matchedMonth)
            val mName = matchedMonth.getDisplayName(TextStyle.SHORT, Locale.US)
            return PeriodWindow("$mName $year", startOf(ym.atDay(1)), startOf(ym.plusMonths(1).atDay(1)), true)
        }

        // Explicit 4-digit year alone (e.g. "2025 expenses")
        if (explicitYear != null) {
            return PeriodWindow(
                "$explicitYear",
                startOf(LocalDate.of(explicitYear, 1, 1)),
                startOf(LocalDate.of(explicitYear + 1, 1, 1)),
                true
            )
        }

        // Last month / this month
        if (q.contains("last month") || q.contains("previous month")) {
            return PeriodWindow("Last Month", startOf(prevYm.atDay(1)), startOf(currentYm.atDay(1)), true)
        }
        if (q.contains("this month")) {
            return PeriodWindow("This Month", startOf(currentYm.atDay(1)), startOf(currentYm.plusMonths(1).atDay(1)), true)
        }

        return PeriodWindow("This Month", startOf(currentYm.atDay(1)), startOf(currentYm.plusMonths(1).atDay(1)), false)
    }

    fun answer(
        query: String,
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        selectedWalletId: Long? = null,
        displayCurrencyCode: String? = null,
        ratesToInr: Map<String, Double> = FxRateStore.DEFAULT_RATES_TO_INR
    ): AskLedgeKitAnswer {
        val q = query.trim().lowercase(Locale.US)
        val currency = wallets.firstOrNull { it.id == selectedWalletId }?.currencySymbol?.ifBlank { null }
            ?: LedgerQueries.primaryCurrencySymbol(wallets)
        if (q.isBlank()) {
            return AskLedgeKitAnswer(
                headline = "Ask anything about your finances",
                primaryValue = "Local & Private",
                details = listOf("Try asking about last year expenses, Swiggy spend, top merchants, net worth, business profit, or forecasts.")
            )
        }

        // 0. Greetings & help
        val strippedGreeting = q.replace(Regex("[!?.]+$"), "").trim()
        val greetings = setOf("hi", "hello", "hey", "vanakkam", "good morning", "good afternoon", "good evening", "help", "what can you do")
        if (strippedGreeting in greetings) {
            return AskLedgeKitAnswer(
                headline = "Hi! How can I help?",
                primaryValue = "Ready to check your ledger",
                details = listOf(
                    "Spending & periods: \"spent today\", \"last year expenses\", \"Nov 2025\", \"all time\"",
                    "Merchants & categories: \"Swiggy\", \"petrol\", \"top merchants\", \"category breakdown\"",
                    "Balances & business: \"net worth\", \"wallet balances\", \"monthly business P&L\", \"pending loans\""
                )
            )
        }

        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val currentYm = YearMonth.from(today)
        val prevYm = currentYm.minusMonths(1)
        val period = resolvePeriod(q, today, zoneId)
        val periodLabel = period.label
        val periodRange = TimeRange(period.startMillis, period.endMillis)
        val catMap = categories.associateBy { it.id }
        val scopedTransactions = LedgerQueries.scopeTransactions(
            transactions = transactions,
            wallets = wallets,
            selectedWalletId = selectedWalletId,
            includeIncomingTransfers = false
        )

        // 1. Net worth / total balance / assets
        if (q.contains("net worth") || q.contains("networth") || q.contains("total balance") || q.contains("assets") || q.contains("liabilities")) {
            val nw = NetWorthEngine.compute(
                wallets = wallets,
                transactions = transactions,
                nowMillis = nowMillis,
                zoneId = zoneId,
                displayCurrencyCode = displayCurrencyCode,
                ratesToInr = ratesToInr
            )
            return AskLedgeKitAnswer(
                headline = "Current Net Worth",
                primaryValue = formatMoney(nw.netWorthPaise, nw.currencySymbol),
                details = listOf(
                    "Total Assets: ${formatMoney(nw.totalAssetsPaise, nw.currencySymbol)} (Wallets ${formatMoney(nw.walletAssetsPaise, nw.currencySymbol)}, Lent ${formatMoney(nw.lentReceivablesPaise, nw.currencySymbol)})",
                    "Total Liabilities: ${formatMoney(nw.totalLiabilitiesPaise, nw.currencySymbol)} (Credit/Loans ${formatMoney(nw.walletLiabilitiesPaise, nw.currencySymbol)}, Borrowed ${formatMoney(nw.borrowedPayablesPaise, nw.currencySymbol)})"
                )
            )
        }

        // 2. Debts / owe / lent / borrowed / IOU (checked before generic balance queries so "loan balance" works)
        if (q.contains("owe") || q.contains("debt") || q.contains("borrow") || q.contains("lent") || q.contains("loan") || q.contains("iou") || q.contains("receiv")) {
            val lentPaise = LedgerQueries.lentPaise(scopedTransactions, nowMillis = nowMillis, zoneId = zoneId)
            val borrowedPaise = LedgerQueries.borrowedPaise(scopedTransactions, nowMillis = nowMillis, zoneId = zoneId)
            val netDebtPosition = lentPaise - borrowedPaise
            val debtTxs = scopedTransactions.filter {
                LedgerQueries.isCounted(it, nowMillis, zoneId) &&
                    (it.type == TxType.BORROWED || it.type == TxType.LENT)
            }
                .sortedByDescending { it.dateMillis }
                .take(10)
            return AskLedgeKitAnswer(
                headline = "Loans, Debts & Receivables",
                primaryValue = if (netDebtPosition >= 0L) {
                    "+${formatMoney(netDebtPosition, currency)} net receivable"
                } else {
                    "${formatMoney(netDebtPosition, currency)} net payable"
                },
                details = listOf(
                    "Others owe you (Lent): ${formatMoney(lentPaise, currency)}",
                    "You owe others (Borrowed): ${formatMoney(borrowedPaise, currency)}"
                ),
                matchingTransactions = debtTxs
            )
        }

        // 3. Business profit / sales / closing / P&L (honors explicit resolved period)
        if (q.contains("business") || q.contains("profit") || q.contains("p&l") || q.contains("sales") || q.contains("kulfi") || q.contains("closing")) {
            if (q.contains("today") || q.contains("closing")) {
                val daily = BusinessFinanceEngine.computeDailyClosing(wallets, categories, transactions, nowMillis, zoneId)
                return AskLedgeKitAnswer(
                    headline = "Today's Business Closing (${daily.dateLabel})",
                    primaryValue = formatMoney(daily.netProfitPaise, daily.currencySymbol),
                    details = listOf(
                        "Sales: ${formatMoney(daily.salesPaise, daily.currencySymbol)} • Expenses: ${formatMoney(daily.expensesPaise, daily.currencySymbol)}",
                        "Transactions logged today: ${daily.txCount}"
                    )
                )
            }
            if (period.wasExplicit) {
                val pnl = BusinessFinanceEngine.computePeriodPnL(
                    wallets = wallets,
                    categories = categories,
                    transactions = transactions,
                    startMillis = period.startMillis,
                    endMillisInclusive = period.endMillis,
                    periodLabel = periodLabel,
                    nowMillis = nowMillis,
                    zoneId = zoneId
                )
                return AskLedgeKitAnswer(
                    headline = "Business P&L (${pnl.monthLabel})",
                    primaryValue = "${formatMoney(pnl.netProfitPaise, pnl.currencySymbol)} net",
                    details = listOf(
                        "Revenue: ${formatMoney(pnl.revenuePaise, pnl.currencySymbol)} • COGS/Stock: ${formatMoney(pnl.cogsPaise, pnl.currencySymbol)}",
                        "Operating Expenses: ${formatMoney(pnl.operatingExpensePaise, pnl.currencySymbol)} • Gross Profit: ${formatMoney(pnl.grossProfitPaise, pnl.currencySymbol)}",
                        "Net Margin: ${String.format(Locale.US, "%.1f%%", pnl.marginPercent)}"
                    )
                )
            }
            val pnl = BusinessFinanceEngine.computeMonthlyPnL(wallets, categories, transactions, nowMillis, zoneId)
            return AskLedgeKitAnswer(
                headline = "Business P&L (${pnl.monthLabel})",
                primaryValue = "${formatMoney(pnl.netProfitPaise, pnl.currencySymbol)} net",
                details = listOf(
                    "Revenue: ${formatMoney(pnl.revenuePaise, pnl.currencySymbol)} • COGS/Stock: ${formatMoney(pnl.cogsPaise, pnl.currencySymbol)}",
                    "Operating Expenses: ${formatMoney(pnl.operatingExpensePaise, pnl.currencySymbol)} • Gross Profit: ${formatMoney(pnl.grossProfitPaise, pnl.currencySymbol)}",
                    "Net Margin: ${String.format(Locale.US, "%.1f%%", pnl.marginPercent)} (Last month net: ${formatMoney(pnl.prevMonthNetProfitPaise, pnl.currencySymbol)})"
                )
            )
        }

        // 4. Wallet / account balances (guarded against spending/merchant queries like "Swiggy spend from HDFC wallet")
        val hasSpendIntent = q.contains("spend") || q.contains("spent") || q.contains("expense") || q.contains("paid") || q.contains("from ")
        if ((q.contains("wallet") || q.contains("accounts") || q.contains("balance")) && !hasSpendIntent) {
            val nw = NetWorthEngine.compute(
                wallets = wallets,
                transactions = transactions,
                nowMillis = nowMillis,
                zoneId = zoneId,
                displayCurrencyCode = displayCurrencyCode,
                ratesToInr = ratesToInr
            )
            val balancesByWallet = LedgerQueries.walletBalancesPaise(wallets, transactions, nowMillis, zoneId)
            val walletLines = wallets.map { w ->
                val bal = balancesByWallet[w.id] ?: w.effectiveInitialBalancePaise
                "${w.name}: ${formatMoney(bal, w.currencySymbol.ifBlank { currency })}"
            }
            return AskLedgeKitAnswer(
                headline = "Wallet Balances",
                primaryValue = formatMoney(nw.walletAssetsPaise - nw.walletLiabilitiesPaise, nw.currencySymbol),
                details = walletLines.ifEmpty { listOf("No wallets found.") }
            )
        }

        // 5. Category increase / comparison vs last month
        if (q.contains("increase") || q.contains("compare") || q.contains("spike") || q.contains("vs last")) {
            val curRange = LedgerQueries.calendarMonth(currentYm, zoneId)
            val prevRange = LedgerQueries.calendarMonth(prevYm, zoneId)
            val curByCat = LedgerQueries.expenseByCategoryPaise(scopedTransactions, categories, curRange, nowMillis = nowMillis, zoneId = zoneId)
            val prevByCat = LedgerQueries.expenseByCategoryPaise(scopedTransactions, categories, prevRange, nowMillis = nowMillis, zoneId = zoneId)

            val allCatIds = (curByCat.keys + prevByCat.keys).distinct()
            val deltas = allCatIds.map { cid ->
                val cur = curByCat[cid] ?: 0L
                val prev = prevByCat[cid] ?: 0L
                Triple(catMap[cid]?.name ?: "Uncategorized", cur - prev, cur to prev)
            }.sortedByDescending { it.second }

            val topInc = deltas.firstOrNull { it.second > 0L }
            return if (topInc != null) {
                val top3 = deltas.filter { it.second > 0L }.take(3).map { (name, diff, pair) ->
                    "$name: +${formatMoney(diff, currency)} (${formatMoney(pair.second, currency)} → ${formatMoney(pair.first, currency)})"
                }
                AskLedgeKitAnswer(
                    headline = "Biggest Category Increase vs Last Month",
                    primaryValue = "${topInc.first} (+${formatMoney(topInc.second, currency)})",
                    details = top3
                )
            } else {
                AskLedgeKitAnswer(
                    headline = "Month-over-Month Spending",
                    primaryValue = "No category spikes",
                    details = listOf("Your category spending this month is at or below last month's levels.")
                )
            }
        }

        // 6. Spending forecast / cash-flow prediction
        if (q.contains("forecast") || q.contains("predict") || q.contains("projection") || q.contains("cash flow") || q.contains("burn rate")) {
            val curRange = LedgerQueries.calendarMonth(currentYm, zoneId)
            val curExp = LedgerQueries.expensePaise(scopedTransactions, curRange, nowMillis, zoneId)
            val curInc = LedgerQueries.incomePaise(scopedTransactions, curRange, nowMillis, zoneId)

            val daysElapsed = today.dayOfMonth.coerceAtLeast(1)
            val daysInMonth = currentYm.lengthOfMonth()
            val dailyRunRate = curExp / daysElapsed
            val projectedMonthSpend = (curExp * daysInMonth) / daysElapsed
            val projectedNet = curInc - projectedMonthSpend

            return AskLedgeKitAnswer(
                headline = "Projected Month-End Spending",
                primaryValue = formatMoney(projectedMonthSpend, currency),
                details = listOf(
                    "Spent so far ($daysElapsed/$daysInMonth days): ${formatMoney(curExp, currency)}",
                    "Daily burn rate: ${formatMoney(dailyRunRate, currency)}/day",
                    "Projected net cash flow (vs. current income): ${formatMoney(projectedNet, currency)}"
                )
            )
        }

        val periodTxs = scopedTransactions.filter {
            LedgerQueries.isCounted(it, nowMillis, zoneId) && it.dateMillis in periodRange
        }

        // 7. Top merchants
        if (q.contains("merchant") || q.contains("where did i spend") || q.contains("most spent at")) {
            val expenses = periodTxs.filter { it.type == TxType.EXPENSE }
            val grouped = expenses.groupBy { it.title.trim().ifBlank { "Other" } }
                .map { (name, list) -> Triple(name, list.sumOf { it.effectiveAmountPaise }, list.size) }
                .sortedByDescending { it.second }
            val top = grouped.firstOrNull()
            return AskLedgeKitAnswer(
                headline = "Top Merchants ($periodLabel)",
                primaryValue = top?.let { "${it.first} (${formatMoney(it.second, currency)})" } ?: "No expenses",
                details = grouped.take(5).mapIndexed { idx, (name, amt, cnt) ->
                    "${idx + 1}. $name — ${formatMoney(amt, currency)} ($cnt tx)"
                }.ifEmpty { listOf("No paid expenses recorded in $periodLabel.") },
                matchingTransactions = expenses.sortedByDescending { it.effectiveAmountPaise }.take(5)
            )
        }

        // 8. Category breakdown (grouped by parent category to match Analytics & LedgerQueries)
        if (q.contains("breakdown") || q.contains("categories") || q.contains("by category")) {
            val byParent = LedgerQueries.expenseByCategoryPaise(
                transactions = scopedTransactions,
                categories = categories,
                range = periodRange,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
            val totalExpPaise = byParent.values.sum()
            val totalExpDenom = totalExpPaise.coerceAtLeast(1L)
            val byCat = byParent.entries
                .map { (parentId, sum) -> (catMap[parentId]?.name ?: "Uncategorized") to sum }
                .sortedByDescending { it.second }
            return AskLedgeKitAnswer(
                headline = "Category Breakdown ($periodLabel)",
                primaryValue = formatMoney(totalExpPaise, currency),
                details = byCat.take(5).map { (name, amt) ->
                    val pct = (amt * 100.0) / totalExpDenom
                    "$name: ${formatMoney(amt, currency)} (${String.format(Locale.US, "%.0f%%", pct)})"
                }.ifEmpty { listOf("No paid expenses in $periodLabel.") }
            )
        }

        // 9. Top / biggest expenses
        if (q.contains("top") || q.contains("biggest") || q.contains("largest") || q.contains("highest") || q.contains("most expensive")) {
            val topTxs = periodTxs
                .filter { it.type == TxType.EXPENSE }
                .sortedByDescending { it.effectiveAmountPaise }
                .take(5)
            val topSum = topTxs.sumOf { it.effectiveAmountPaise }
            return AskLedgeKitAnswer(
                headline = "Top Expenses ($periodLabel)",
                primaryValue = formatMoney(topSum, currency),
                details = topTxs.mapIndexed { idx, tx ->
                    "${idx + 1}. ${tx.title.ifBlank { "Expense" }} — ${formatMoney(tx.effectiveAmountPaise, currency)}"
                }.ifEmpty { listOf("No paid expenses recorded in $periodLabel.") },
                matchingTransactions = topTxs
            )
        }

        // 10. Specific category lookup (ignoring generic words like "expense" / "income" so "last year expense?" isn't hijacked!)
        val matchedCategory = categories
            .filter { cat ->
                val n = cat.name.trim().lowercase(Locale.US)
                n.length >= 3 && n !in GENERIC_CATEGORY_STOPWORDS && Regex("""\b${Regex.escape(n)}\b""").containsMatchIn(q)
            }
            .maxByOrNull { it.name.length }

        if (matchedCategory != null) {
            val catIds = mutableSetOf(matchedCategory.id)
            val queue = ArrayDeque<Long>()
            queue.add(matchedCategory.id)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (cat in categories) {
                    if (cat.parentCategoryId == curr && catIds.add(cat.id)) {
                        queue.add(cat.id)
                    }
                }
            }
            val targetType = if (matchedCategory.isIncome) TxType.INCOME else TxType.EXPENSE
            var matches = periodTxs
                .filter { it.type == targetType && it.categoryId in catIds }
                .sortedByDescending { it.dateMillis }
            var effectiveLabel = periodLabel
            if (matches.isEmpty() && !period.wasExplicit) {
                matches = scopedTransactions.filter {
                    LedgerQueries.isCounted(it, nowMillis, zoneId) && it.type == targetType && it.categoryId in catIds
                }.sortedByDescending { it.dateMillis }
                if (matches.isNotEmpty()) effectiveLabel = "All Time"
            }
            val totalPaise = matches.sumOf { it.effectiveAmountPaise }
            return AskLedgeKitAnswer(
                headline = "${matchedCategory.name} ($effectiveLabel)",
                primaryValue = formatMoney(totalPaise, currency),
                details = listOf(
                    "${matches.size} transaction(s) matched",
                    "Average: ${formatMoney(if (matches.isNotEmpty()) totalPaise / matches.size else 0L, currency)}"
                ),
                matchingTransactions = matches.take(8)
            )
        }

        // 11. Free-text merchant / title / note keyword search (e.g. "Swiggy last year", "Zomato", "petrol")
        val searchTokens = Regex("""[a-z0-9]+""").findAll(q)
            .map { it.value }
            .filter { it.length >= 3 && it !in QUERY_STOPWORDS && !it.matches(Regex("""20\d{2}""")) }
            .toList()

        if (searchTokens.isNotEmpty()) {
            val wantsIncomeSearch = q.contains("income") || q.contains("earned") || q.contains("salary") || q.contains("received")
            val targetSearchType = if (wantsIncomeSearch) TxType.INCOME else TxType.EXPENSE
            fun matchesTokens(tx: TransactionEntity): Boolean {
                if (tx.type != targetSearchType) return false
                val hay = "${tx.title} ${tx.note} ${catMap[tx.categoryId]?.name.orEmpty()}".lowercase(Locale.US)
                return searchTokens.all { tok -> hay.contains(tok) }
            }
            var matches = periodTxs.filter(::matchesTokens).sortedByDescending { it.dateMillis }
            var effectiveLabel = periodLabel
            if (matches.isEmpty() && !period.wasExplicit) {
                matches = scopedTransactions.filter {
                    LedgerQueries.isCounted(it, nowMillis, zoneId) && matchesTokens(it)
                }.sortedByDescending { it.dateMillis }
                if (matches.isNotEmpty()) effectiveLabel = "All Time"
            }
            if (matches.isNotEmpty()) {
                val totalPaise = matches.sumOf { it.effectiveAmountPaise }
                val labelTerm = searchTokens.joinToString(" ").replaceFirstChar { it.uppercase() }
                return AskLedgeKitAnswer(
                    headline = "$labelTerm ($effectiveLabel)",
                    primaryValue = formatMoney(totalPaise, currency),
                    details = listOf(
                        "${matches.size} matching transaction(s)",
                        "Average: ${formatMoney(totalPaise / matches.size, currency)}"
                    ),
                    matchingTransactions = matches.take(8)
                )
            }
        }

        // 12. Dedicated Income summary for the requested period
        if (q.contains("income") || q.contains("earned") || q.contains("salary") || q.contains("earning")) {
            val incTxs = periodTxs.filter { it.type == TxType.INCOME }.sortedByDescending { it.dateMillis }
            val totalInc = LedgerQueries.incomePaise(scopedTransactions, periodRange, nowMillis, zoneId)
            val topSources = incTxs.groupBy { catMap[it.categoryId]?.name ?: "Income" }
                .map { (n, l) -> n to l.sumOf { it.effectiveAmountPaise } }
                .sortedByDescending { it.second }
                .take(3)
                .map { (n, a) -> "$n: ${formatMoney(a, currency)}" }
            return AskLedgeKitAnswer(
                headline = "Income ($periodLabel)",
                primaryValue = formatMoney(totalInc, currency),
                details = listOf("${incTxs.size} income transaction(s)") + topSources,
                matchingTransactions = incTxs.take(5)
            )
        }

        // 12b. Guard: don't blindly dump a monthly summary for unrecognized words (e.g. "poda", unmatched merchant)
        val hasSummaryIntent = period.wasExplicit || listOf(
            "spend", "spent", "spending", "expense", "expenses", "summary", "total", "overview",
            "how much", "paid", "cost", "money", "cash", "transaction", "transactions", "report",
            "saving", "savings", "budget"
        ).any { q.contains(it) }

        if (!hasSummaryIntent) {
            return if (searchTokens.isNotEmpty()) {
                AskLedgeKitAnswer(
                    headline = "No matches for \"${query.trim()}\"",
                    primaryValue = "0 results",
                    details = listOf(
                        "No transactions, categories, or wallets matched your query.",
                        "Try asking: \"spent this month\", \"last year expenses\", \"Swiggy\", \"top merchants\", \"net worth\", or \"business P&L\"."
                    )
                )
            } else {
                AskLedgeKitAnswer(
                    headline = "I didn't catch that",
                    primaryValue = "Try a finance query",
                    details = listOf(
                        "Ask about a merchant (e.g. \"Swiggy\"), a time period (\"spent today\", \"last year expenses\"), or tap a quick prompt below."
                    )
                )
            }
        }

        // 13. Rich overall Expense & Cash-Flow Summary for the requested period (including top 3 categories!)
        val expTxs = periodTxs.filter { it.type == TxType.EXPENSE }
        val totalExp = LedgerQueries.expensePaise(scopedTransactions, periodRange, nowMillis, zoneId)
        val totalInc = LedgerQueries.incomePaise(scopedTransactions, periodRange, nowMillis, zoneId)
        val topCats = LedgerQueries.expenseByCategoryPaise(
            transactions = scopedTransactions,
            categories = categories,
            range = periodRange,
            nowMillis = nowMillis,
            zoneId = zoneId
        ).entries
            .map { (parentId, sum) -> (catMap[parentId]?.name ?: "Uncategorized") to sum }
            .sortedByDescending { it.second }
            .take(3)
            .joinToString(", ") { (n, a) -> "$n (${formatMoney(a, currency)})" }

        val details = buildList {
            add("Income: ${formatMoney(totalInc, currency)} • Net Savings: ${formatMoney(totalInc - totalExp, currency)}")
            add("Total transactions: ${periodTxs.size} (${expTxs.size} expenses)")
            if (topCats.isNotBlank()) add("Top categories: $topCats")
        }

        return AskLedgeKitAnswer(
            headline = "Summary ($periodLabel)",
            primaryValue = "${formatMoney(totalExp, currency)} spent",
            details = details,
            matchingTransactions = expTxs.sortedByDescending { it.dateMillis }.take(5)
        )
    }

    internal fun formatMoney(paise: Long, currencySymbol: String): String {
        val sign = if (paise < 0L) "-" else ""
        val absVal = abs(paise) / 100.0
        return if (abs(paise) % 100L == 0L) {
            String.format(Locale.US, "%s%s%,.0f", sign, currencySymbol, absVal)
        } else {
            String.format(Locale.US, "%s%s%,.2f", sign, currencySymbol, absVal)
        }
    }
}
