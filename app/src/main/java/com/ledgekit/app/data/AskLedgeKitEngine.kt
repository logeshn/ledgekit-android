package com.ledgekit.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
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
        "How much did I spend on food this month?",
        "Which category increased compared to last month?",
        "What is my net worth?",
        "What is my business profit this month?",
        "Forecast my spending for this month",
        "How much do I owe or receive?",
        "Show my top expenses this month"
    )

    fun answer(
        query: String,
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): AskLedgeKitAnswer {
        val q = query.trim().lowercase(Locale.US)
        val currency = wallets.firstOrNull()?.currencySymbol?.ifBlank { "₹" } ?: "₹"
        if (q.isBlank()) {
            return AskLedgeKitAnswer(
                headline = "Ask anything about your finances",
                primaryValue = "Local & Private",
                details = listOf("Try asking about food spend, monthly comparisons, net worth, business profit, debts, or spending forecasts.")
            )
        }

        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val currentYm = YearMonth.from(today)
        val prevYm = currentYm.minusMonths(1)
        val useLastMonth = q.contains("last month") || q.contains("previous month")
        val useToday = q.contains("today")

        val (periodLabel, periodStart, periodEnd) = when {
            useToday -> Triple(
                "Today",
                today.atStartOfDay(zoneId).toInstant().toEpochMilli(),
                today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            )
            useLastMonth -> Triple(
                "Last Month",
                prevYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli(),
                currentYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            )
            else -> Triple(
                "This Month",
                currentYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli(),
                currentYm.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            )
        }

        // 1. Net worth / total balance
        if (q.contains("net worth") || q.contains("networth") || q.contains("total balance") || q.contains("assets")) {
            val nw = NetWorthEngine.compute(wallets, transactions, nowMillis, zoneId)
            return AskLedgeKitAnswer(
                headline = "Current Net Worth",
                primaryValue = formatMoney(nw.netWorthPaise, nw.currencySymbol),
                details = listOf(
                    "Total Assets: ${formatMoney(nw.totalAssetsPaise, nw.currencySymbol)} (Wallets ${formatMoney(nw.walletAssetsPaise, nw.currencySymbol)}, Lent ${formatMoney(nw.lentReceivablesPaise, nw.currencySymbol)})",
                    "Total Liabilities: ${formatMoney(nw.totalLiabilitiesPaise, nw.currencySymbol)} (Credit/Loans ${formatMoney(nw.walletLiabilitiesPaise, nw.currencySymbol)}, Borrowed ${formatMoney(nw.borrowedPayablesPaise, nw.currencySymbol)})"
                )
            )
        }

        // 2. Debts / owe / lent / borrowed
        if (q.contains("owe") || q.contains("debt") || q.contains("borrow") || q.contains("lent") || q.contains("receiv")) {
            val nw = NetWorthEngine.compute(wallets, transactions, nowMillis, zoneId)
            val netDebtPosition = nw.lentReceivablesPaise - nw.borrowedPayablesPaise
            val debtTxs = transactions.filter { it.isPaid && (it.type == TxType.BORROWED || it.type == TxType.LENT) }
                .sortedByDescending { it.dateMillis }
                .take(10)
            return AskLedgeKitAnswer(
                headline = "Debts & Receivables",
                primaryValue = if (netDebtPosition >= 0L) {
                    "+${formatMoney(netDebtPosition, currency)} net receivable"
                } else {
                    "${formatMoney(netDebtPosition, currency)} net payable"
                },
                details = listOf(
                    "Others owe you (Lent): ${formatMoney(nw.lentReceivablesPaise, currency)}",
                    "You owe others (Borrowed): ${formatMoney(nw.borrowedPayablesPaise, currency)}"
                ),
                matchingTransactions = debtTxs
            )
        }

        // 3. Business profit / sales / closing / P&L
        if (q.contains("business") || q.contains("profit") || q.contains("p&l") || q.contains("sales") || q.contains("kulfi") || q.contains("closing")) {
            if (useToday || q.contains("closing")) {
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

        // 4. Category increase / comparison vs last month
        if (q.contains("increase") || q.contains("compare") || q.contains("spike") || q.contains("vs last")) {
            val curStart = currentYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val curEnd = currentYm.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val prevStart = prevYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

            val catMap = categories.associateBy { it.id }
            val curByCat = mutableMapOf<Long, Long>()
            val prevByCat = mutableMapOf<Long, Long>()

            for (tx in transactions) {
                if (!tx.isPaid || tx.type != TxType.EXPENSE) continue
                if (tx.dateMillis in curStart until curEnd) {
                    curByCat[tx.categoryId] = (curByCat[tx.categoryId] ?: 0L) + tx.effectiveAmountPaise
                } else if (tx.dateMillis in prevStart until curStart) {
                    prevByCat[tx.categoryId] = (prevByCat[tx.categoryId] ?: 0L) + tx.effectiveAmountPaise
                }
            }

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

        // 5. Spending forecast / cash-flow prediction
        if (q.contains("forecast") || q.contains("predict") || q.contains("projection") || q.contains("cash flow")) {
            val curStart = currentYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val curEnd = currentYm.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            val curExp = transactions
                .filter { it.isPaid && it.type == TxType.EXPENSE && it.dateMillis in curStart until curEnd }
                .sumOf { it.effectiveAmountPaise }
            val curInc = transactions
                .filter { it.isPaid && it.type == TxType.INCOME && it.dateMillis in curStart until curEnd }
                .sumOf { it.effectiveAmountPaise }

            val daysElapsed = today.dayOfMonth.coerceAtLeast(1)
            val daysInMonth = currentYm.lengthOfMonth()
            val dailyRunRate = curExp / daysElapsed
            val projectedMonthSpend = dailyRunRate * daysInMonth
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

        // 6. Top / biggest expenses
        if (q.contains("top") || q.contains("biggest") || q.contains("largest") || q.contains("highest")) {
            val topTxs = transactions
                .filter { it.isPaid && it.type == TxType.EXPENSE && it.dateMillis in periodStart until periodEnd }
                .sortedByDescending { it.effectiveAmountPaise }
                .take(5)
            val topSum = topTxs.sumOf { it.effectiveAmountPaise }
            return AskLedgeKitAnswer(
                headline = "Top Expenses ($periodLabel)",
                primaryValue = formatMoney(topSum, currency),
                details = topTxs.mapIndexed { idx, tx ->
                    "${idx + 1}. ${tx.title.ifBlank { "Expense" }} — ${formatMoney(tx.effectiveAmountPaise, currency)}"
                }.ifEmpty { listOf("No paid expenses recorded in this period.") },
                matchingTransactions = topTxs
            )
        }

        // 7. Category / merchant keyword spend lookup (e.g. "how much did I spend on food/swiggy/fuel this month?")
        val periodTxs = transactions.filter { it.isPaid && it.dateMillis in periodStart until periodEnd }
        val matchedCategory = categories.firstOrNull { cat ->
            val n = cat.name.trim().lowercase(Locale.US)
            n.length >= 3 && q.contains(n)
        }
        if (matchedCategory != null) {
            val catIds = buildSet {
                add(matchedCategory.id)
                categories.filter { it.parentCategoryId == matchedCategory.id }.forEach { add(it.id) }
            }
            val matches = periodTxs.filter { it.categoryId in catIds }.sortedByDescending { it.dateMillis }
            val totalPaise = matches.sumOf { it.effectiveAmountPaise }
            return AskLedgeKitAnswer(
                headline = "${matchedCategory.name} ($periodLabel)",
                primaryValue = formatMoney(totalPaise, currency),
                details = listOf(
                    "${matches.size} transaction(s) matched",
                    "Average: ${formatMoney(if (matches.isNotEmpty()) totalPaise / matches.size else 0L, currency)}"
                ),
                matchingTransactions = matches.take(8)
            )
        }

        // Fallback: total income & expenses for the requested period
        val totalExp = periodTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.effectiveAmountPaise }
        val totalInc = periodTxs.filter { it.type == TxType.INCOME }.sumOf { it.effectiveAmountPaise }
        return AskLedgeKitAnswer(
            headline = "Summary ($periodLabel)",
            primaryValue = "${formatMoney(totalExp, currency)} spent",
            details = listOf(
                "Income: ${formatMoney(totalInc, currency)}",
                "Net Savings: ${formatMoney(totalInc - totalExp, currency)}",
                "Total transactions: ${periodTxs.size}"
            ),
            matchingTransactions = periodTxs.sortedByDescending { it.dateMillis }.take(5)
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
