package com.ledgekit.app.viewmodel

import com.ledgekit.app.data.AssociatedTitleEntity
import com.ledgekit.app.data.BudgetEntity
import com.ledgekit.app.data.CategoryEmojiHelper
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.CurrencyCatalog
import com.ledgekit.app.data.CurrencySubtotal
import com.ledgekit.app.data.GoalEntity
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.WalletEntity
import com.ledgekit.app.data.effectiveInitialBalancePaise

data class FinanceUiState(
    val wallets: List<WalletEntity> = emptyList(),
    val selectedWalletId: Long? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val associatedTitles: List<AssociatedTitleEntity> = emptyList(),
    val darkTheme: Boolean = true,
    val accentHex: Long = 0xFF2563EB,
    val userEmail: String? = null,
    val userName: String? = null,
    val lastDriveSyncMillis: Long = 0L,
    val biometricLockEnabled: Boolean = false,
    val onboardingCompleted: Boolean = true,
    val authHydrated: Boolean = false,
    val ledgerHydrated: Boolean = false
) {
    private val categoryById: Map<Long, CategoryEntity> by lazy {
        categories.associateBy { it.id }
    }

    private fun endOfTodayMillis(): Long = LedgerQueries.endOfDayMillis()

    fun isUpcoming(tx: TransactionEntity, cutoffMillis: Long = endOfTodayMillis()): Boolean =
        !tx.isPaid || tx.dateMillis > cutoffMillis

    private val walletBalancesPaise: Map<Long, Long> by lazy {
        LedgerQueries.walletBalancesPaise(wallets, transactions)
    }

    private val walletBalances: Map<Long, Double> by lazy {
        walletBalancesPaise.mapValues { (_, paise) -> Money.fromPaise(paise) }
    }

    val filteredTransactions: List<TransactionEntity> by lazy {
        LedgerQueries.scopeTransactions(transactions, wallets, selectedWalletId)
    }

    val analyticsTransactions: List<TransactionEntity>
        get() = filteredTransactions

    fun categoryEmoji(catId: Long): String {
        val cat = categoryById[catId] ?: return "🏷️"
        val parent = cat.parentCategoryId?.let { categoryById[it] }
        return CategoryEmojiHelper.emojiFor(cat, parent?.name)
    }

    fun categoryDisplayName(catId: Long): String {
        val cat = categoryById[catId] ?: return "Other"
        val parent = cat.parentCategoryId?.let { categoryById[it] }
        val em = CategoryEmojiHelper.emojiFor(cat, parent?.name)
        return if (parent != null) "$em ${parent.name} › ${cat.name}" else "$em ${cat.name}"
    }

    fun walletBalance(wallet: WalletEntity): Double =
        walletBalances[wallet.id] ?: Money.fromPaise(wallet.effectiveInitialBalancePaise)

    val currencySubtotals: List<CurrencySubtotal> by lazy {
        CurrencyCatalog.computeSubtotals(wallets, walletBalances)
    }

    val isMultiCurrency: Boolean
        get() = currencySubtotals.size > 1

    val primaryCurrencyIso: String
        get() = CurrencyCatalog.resolveIsoCode(totalBalanceCurrencySymbol)

    val totalBalance: Double by lazy {
        if (selectedWalletId == null) {
            val primaryIso = CurrencyCatalog.resolveIsoCode(wallets.firstOrNull()?.currencySymbol ?: "₹")
            val totalPaise = wallets
                .filter { CurrencyCatalog.resolveIsoCode(it.currencySymbol) == primaryIso }
                .sumOf { walletBalancesPaise[it.id] ?: it.effectiveInitialBalancePaise }
            Money.fromPaise(totalPaise)
        } else {
            wallets.firstOrNull { it.id == selectedWalletId }?.let { walletBalance(it) } ?: 0.0
        }
    }

    val totalBalanceCurrencySymbol: String
        get() = wallets.firstOrNull { it.id == selectedWalletId }?.currencySymbol
            ?: wallets.firstOrNull()?.currencySymbol ?: "₹"

    val monthIncome: Double by lazy {
        Money.fromPaise(
            LedgerQueries.incomePaise(analyticsTransactions, LedgerQueries.currentCalendarMonth())
        )
    }

    val monthExpense: Double by lazy {
        Money.fromPaise(
            LedgerQueries.expensePaise(analyticsTransactions, LedgerQueries.currentCalendarMonth())
        )
    }

    fun budgetSpent(budget: BudgetEntity): Double =
        SpendAlertManager.calculateBudgetSpent(
            budget = budget,
            transactions = transactions,
            categories = categories,
            wallets = wallets,
            selectedWalletId = selectedWalletId
        )
}

data class SyncedRepairSummary(
    val updatedCategories: Int,
    val fixedDates: Int,
    val removedDuplicates: Int,
    val removedInvalidDates: Int,
    val removedFailed: Int = 0
)
