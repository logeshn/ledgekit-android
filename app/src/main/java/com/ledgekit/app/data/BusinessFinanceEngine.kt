package com.ledgekit.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class PaymentChannelBreakdown(
    val walletName: String,
    val salesPaise: Long,
    val expensePaise: Long
) {
    val netPaise: Long get() = salesPaise - expensePaise
}

data class DailyBusinessClosing(
    val dateLabel: String,
    val salesPaise: Long,
    val expensesPaise: Long,
    val netProfitPaise: Long,
    val txCount: Int,
    val channelBreakdown: List<PaymentChannelBreakdown>,
    val currencySymbol: String
)

data class MonthlyBusinessPnL(
    val monthLabel: String,
    val revenuePaise: Long,
    val cogsPaise: Long,
    val operatingExpensePaise: Long,
    val grossProfitPaise: Long,
    val netProfitPaise: Long,
    val prevMonthNetProfitPaise: Long,
    val marginPercent: Double,
    val currencySymbol: String
)

/**
 * Pure local Small-Business Finance engine deriving Daily Business Closing
 * and Monthly Profit & Loss (Revenue, COGS, OpEx, Gross & Net Profit) directly
 * from business wallets and business/sales/stock categories.
 */
object BusinessFinanceEngine {
    private val BUSINESS_KEYWORDS = listOf(
        "business", "shop", "store", "kulfi", "sales", "sale", "wholesale",
        "stock", "inventory", "supplier", "vendor", "merchant", "revenue", "client"
    )
    private val COGS_KEYWORDS = listOf(
        "wholesale", "stock", "inventory", "raw material", "supplier", "purchase", "cogs", "goods"
    )

    fun isBusinessWallet(wallet: WalletEntity?): Boolean {
        val name = wallet?.name?.lowercase().orEmpty()
        return BUSINESS_KEYWORDS.any { name.contains(it) }
    }

    fun isBusinessCategory(category: CategoryEntity?, parent: CategoryEntity? = null): Boolean {
        val hay = "${category?.name.orEmpty()} ${parent?.name.orEmpty()}".lowercase()
        return BUSINESS_KEYWORDS.any { hay.contains(it) }
    }

    fun isCogsTransaction(tx: TransactionEntity, category: CategoryEntity?, parent: CategoryEntity?): Boolean {
        val hay = "${tx.title} ${tx.note} ${category?.name.orEmpty()} ${parent?.name.orEmpty()}".lowercase()
        return COGS_KEYWORDS.any { hay.contains(it) }
    }

    fun computeDailyClosing(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyBusinessClosing {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val dayStart = today.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val dayEnd = today.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val walletMap = wallets.associateBy { it.id }
        val catMap = categories.associateBy { it.id }
        val hasDedicatedBusinessWallet = wallets.any { isBusinessWallet(it) }
        val bizCurrency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: LedgerQueries.primaryCurrencySymbol(wallets)
        val bizCurrencyIso = CurrencyCatalog.resolveIsoCode(bizCurrency)

        var sales = 0L
        var expenses = 0L
        var count = 0
        val byWalletSales = linkedMapOf<Long, Long>()
        val byWalletExp = linkedMapOf<Long, Long>()

        for (tx in transactions) {
            if (!tx.isPaid || tx.dateMillis < dayStart || tx.dateMillis >= dayEnd) continue
            if (tx.type != TxType.INCOME && tx.type != TxType.EXPENSE) continue
            val w = walletMap[tx.walletId]
            if (w != null && CurrencyCatalog.resolveIsoCode(w.currencySymbol) != bizCurrencyIso) continue
            val c = catMap[tx.categoryId]
            val p = c?.parentCategoryId?.let { catMap[it] }
            val isBiz = isBusinessWallet(w) || isBusinessCategory(c, p) ||
                (!hasDedicatedBusinessWallet && BUSINESS_KEYWORDS.any { tx.title.lowercase().contains(it) })
            if (!isBiz) continue

            val amt = tx.effectiveAmountPaise
            count++
            if (tx.type == TxType.INCOME) {
                sales += amt
                byWalletSales[tx.walletId] = (byWalletSales[tx.walletId] ?: 0L) + amt
            } else {
                expenses += amt
                byWalletExp[tx.walletId] = (byWalletExp[tx.walletId] ?: 0L) + amt
            }
        }

        val touchedWalletIds = (byWalletSales.keys + byWalletExp.keys).distinct()
        val channels = touchedWalletIds.map { wid ->
            PaymentChannelBreakdown(
                walletName = walletMap[wid]?.name ?: "Wallet #$wid",
                salesPaise = byWalletSales[wid] ?: 0L,
                expensePaise = byWalletExp[wid] ?: 0L
            )
        }.sortedByDescending { it.salesPaise + it.expensePaise }

        val currency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: wallets.firstOrNull()?.currencySymbol
            ?: "₹"

        return DailyBusinessClosing(
            dateLabel = today.toString(),
            salesPaise = sales,
            expensesPaise = expenses,
            netProfitPaise = sales - expenses,
            txCount = count,
            channelBreakdown = channels,
            currencySymbol = currency
        )
    }

    fun computeMonthlyPnL(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthlyBusinessPnL {
        val currentYm = YearMonth.from(Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate())
        val prevYm = currentYm.minusMonths(1)

        val curStart = currentYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val rawCurEnd = currentYm.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val curEnd = minOf(rawCurEnd, LedgerQueries.endOfDayExclusiveMillis(nowMillis, zoneId))
        val prevStart = prevYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

        val walletMap = wallets.associateBy { it.id }
        val catMap = categories.associateBy { it.id }
        val hasDedicatedBusinessWallet = wallets.any { isBusinessWallet(it) }
        val bizCurrency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: LedgerQueries.primaryCurrencySymbol(wallets)
        val bizCurrencyIso = CurrencyCatalog.resolveIsoCode(bizCurrency)

        var revenue = 0L
        var cogs = 0L
        var opEx = 0L
        var prevRev = 0L
        var prevExp = 0L

        for (tx in transactions) {
            if (!tx.isPaid || tx.dateMillis < prevStart || tx.dateMillis >= curEnd) continue
            if (tx.type != TxType.INCOME && tx.type != TxType.EXPENSE) continue
            val w = walletMap[tx.walletId]
            if (w != null && CurrencyCatalog.resolveIsoCode(w.currencySymbol) != bizCurrencyIso) continue
            val c = catMap[tx.categoryId]
            val p = c?.parentCategoryId?.let { catMap[it] }
            val isBiz = isBusinessWallet(w) || isBusinessCategory(c, p) ||
                (!hasDedicatedBusinessWallet && BUSINESS_KEYWORDS.any { tx.title.lowercase().contains(it) })
            if (!isBiz) continue

            val amt = tx.effectiveAmountPaise
            if (tx.dateMillis >= curStart) {
                if (tx.type == TxType.INCOME) {
                    revenue += amt
                } else if (isCogsTransaction(tx, c, p)) {
                    cogs += amt
                } else {
                    opEx += amt
                }
            } else {
                if (tx.type == TxType.INCOME) prevRev += amt else prevExp += amt
            }
        }

        val gross = revenue - cogs
        val net = gross - opEx
        val margin = if (revenue > 0L) (net.toDouble() / revenue.toDouble()) * 100.0 else 0.0
        val currency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: wallets.firstOrNull()?.currencySymbol
            ?: "₹"

        return MonthlyBusinessPnL(
            monthLabel = "${currentYm.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${currentYm.year}",
            revenuePaise = revenue,
            cogsPaise = cogs,
            operatingExpensePaise = opEx,
            grossProfitPaise = gross,
            netProfitPaise = net,
            prevMonthNetProfitPaise = prevRev - prevExp,
            marginPercent = margin,
            currencySymbol = currency
        )
    }

    fun computePeriodPnL(
        wallets: List<WalletEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        startMillis: Long,
        endMillisInclusive: Long,
        periodLabel: String,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): MonthlyBusinessPnL {
        val effectiveEnd = minOf(endMillisInclusive, LedgerQueries.endOfDayMillis(nowMillis, zoneId))
        val walletMap = wallets.associateBy { it.id }
        val catMap = categories.associateBy { it.id }
        val hasDedicatedBusinessWallet = wallets.any { isBusinessWallet(it) }
        val bizCurrency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: LedgerQueries.primaryCurrencySymbol(wallets)
        val bizCurrencyIso = CurrencyCatalog.resolveIsoCode(bizCurrency)

        var revenue = 0L
        var cogs = 0L
        var opEx = 0L

        for (tx in transactions) {
            if (!tx.isPaid || tx.dateMillis < startMillis || tx.dateMillis > effectiveEnd) continue
            if (tx.type != TxType.INCOME && tx.type != TxType.EXPENSE) continue
            val w = walletMap[tx.walletId]
            if (w != null && CurrencyCatalog.resolveIsoCode(w.currencySymbol) != bizCurrencyIso) continue
            val c = catMap[tx.categoryId]
            val p = c?.parentCategoryId?.let { catMap[it] }
            val isBiz = isBusinessWallet(w) || isBusinessCategory(c, p) ||
                (!hasDedicatedBusinessWallet && BUSINESS_KEYWORDS.any { tx.title.lowercase().contains(it) })
            if (!isBiz) continue

            val amt = tx.effectiveAmountPaise
            if (tx.type == TxType.INCOME) {
                revenue += amt
            } else if (isCogsTransaction(tx, c, p)) {
                cogs += amt
            } else {
                opEx += amt
            }
        }

        val gross = revenue - cogs
        val net = gross - opEx
        val margin = if (revenue > 0L) (net.toDouble() / revenue.toDouble()) * 100.0 else 0.0
        val currency = wallets.firstOrNull { isBusinessWallet(it) }?.currencySymbol
            ?: wallets.firstOrNull()?.currencySymbol
            ?: "₹"

        return MonthlyBusinessPnL(
            monthLabel = periodLabel,
            revenuePaise = revenue,
            cogsPaise = cogs,
            operatingExpensePaise = opEx,
            grossProfitPaise = gross,
            netProfitPaise = net,
            prevMonthNetProfitPaise = 0L,
            marginPercent = margin,
            currencySymbol = currency
        )
    }
}
