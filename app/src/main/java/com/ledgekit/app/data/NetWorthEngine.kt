package com.ledgekit.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class WalletNetWorthRow(
    val wallet: WalletEntity,
    val balancePaise: Long,
    val isLiability: Boolean
)

data class NetWorthSummary(
    val netWorthPaise: Long,
    val totalAssetsPaise: Long,
    val totalLiabilitiesPaise: Long,
    val walletAssetsPaise: Long,
    val lentReceivablesPaise: Long,
    val walletLiabilitiesPaise: Long,
    val borrowedPayablesPaise: Long,
    val walletRows: List<WalletNetWorthRow>,
    val currencySymbol: String
)

/**
 * Computes exact minor-unit (paise) Net Worth = Assets - Liabilities across wallets,
 * credit/loan accounts, and Borrowed/Lent debt records.
 */
object NetWorthEngine {
    private val LIABILITY_WALLET_KEYWORDS = listOf(
        "credit", "loan", "emi", "debt", "mortgage", "bnpl", "paylater", "card"
    )

    fun isLiabilityWallet(walletName: String): Boolean {
        val lower = walletName.lowercase()
        if (lower.contains("debit")) return false
        return LIABILITY_WALLET_KEYWORDS.any { lower.contains(it) }
    }

    fun compute(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        displayCurrencyCode: String? = null,
        ratesToInr: Map<String, Double> = FxRateStore.DEFAULT_RATES_TO_INR
    ): NetWorthSummary {
        val endOfTodayMillis = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
            .plusDays(1)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli() - 1L

        // When displayCurrencyCode is null (no FX conversion requested), restrict totals to
        // primary-currency wallets so multi-currency balances are never summed raw.
        val includedWalletIds: Set<Long> = if (displayCurrencyCode != null) {
            wallets.map { it.id }.toSet()
        } else {
            LedgerQueries.primaryCurrencyWalletIds(wallets)
        }
        val scopedWallets = if (includedWalletIds.isEmpty()) wallets else wallets.filter { it.id in includedWalletIds }

        val walletCodeById = wallets.associate { it.id to FxRateStore.resolveCodeFromSymbol(it.currencySymbol) }
        fun toDisplay(paise: Long, walletId: Long): Long {
            val target = displayCurrencyCode ?: return paise
            val src = walletCodeById[walletId] ?: "INR"
            return FxRateStore.convertPaise(paise, src, target, ratesToInr)
        }

        val balances = LedgerQueries.walletBalancesPaise(wallets, transactions, nowMillis, zoneId)
        var lentPaise = 0L
        var borrowedPaise = 0L

        for (tx in transactions) {
            if (!LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue
            if (includedWalletIds.isNotEmpty() && tx.walletId !in includedWalletIds) continue
            val amt = tx.effectiveAmountPaise
            when (tx.type) {
                TxType.BORROWED -> borrowedPaise += toDisplay(amt, tx.walletId)
                TxType.LENT -> lentPaise += toDisplay(amt, tx.walletId)
            }
        }

        var walletAssets = 0L
        var walletLiabilities = 0L
        val rows = scopedWallets.map { w ->
            val rawBal = balances[w.id] ?: w.effectiveInitialBalancePaise
            val displayBal = toDisplay(rawBal, w.id)
            // Negative balance is always a liability; a named credit/loan wallet with a positive
            // balance (overpayment/credit) is treated as an asset so Home & Net Worth never flip signs.
            val liability = rawBal < 0L || (isLiabilityWallet(w.name) && rawBal <= 0L)
            if (liability) {
                walletLiabilities += kotlin.math.abs(displayBal)
            } else {
                walletAssets += displayBal
            }
            WalletNetWorthRow(wallet = w, balancePaise = rawBal, isLiability = liability)
        }

        val totalAssets = walletAssets + lentPaise
        val totalLiabilities = walletLiabilities + borrowedPaise
        val currency = displayCurrencyCode?.let { FxRateStore.symbolForCode(it) }
            ?: wallets.firstOrNull()?.currencySymbol?.ifBlank { "₹" }
            ?: "₹"

        return NetWorthSummary(
            netWorthPaise = totalAssets - totalLiabilities,
            totalAssetsPaise = totalAssets,
            totalLiabilitiesPaise = totalLiabilities,
            walletAssetsPaise = walletAssets,
            lentReceivablesPaise = lentPaise,
            walletLiabilitiesPaise = walletLiabilities,
            borrowedPayablesPaise = borrowedPaise,
            walletRows = rows,
            currencySymbol = currency
        )
    }
}
