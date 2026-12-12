package com.ledgekit.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/**
 * Transactional repository facade over [AppDatabase] and [AppDao].
 *
 * Centralizes atomic multi-step ledger writes (wallet transfers, synced
 * paise/major-unit writes, category reassignment) so ViewModels and
 * background workers share one invariant-enforcing data layer.
 */
class FinanceRepository(
    private val db: AppDatabase,
    private val dao: AppDao = db.dao()
) {
    fun observeWallets(): Flow<List<WalletEntity>> = dao.observeWallets()
    fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()
    fun observeTransactions(): Flow<List<TransactionEntity>> = dao.observeTransactions()
    fun observeBudgets(): Flow<List<BudgetEntity>> = dao.observeBudgets()
    fun observeGoals(): Flow<List<GoalEntity>> = dao.observeGoals()

    suspend fun insertTransactionSynced(tx: TransactionEntity): Long =
        dao.insertTransaction(LedgerInvariants.syncTransactionFromMajor(tx))

    suspend fun insertTransactionsSynced(txs: List<TransactionEntity>): List<Long> =
        if (txs.isEmpty()) emptyList()
        else dao.insertTransactions(txs.map { LedgerInvariants.syncTransactionFromMajor(it) })

    suspend fun insertTransactionsIgnoreConflictsSynced(txs: List<TransactionEntity>) {
        if (txs.isNotEmpty()) {
            dao.insertTransactionsIgnoreConflicts(txs.map { LedgerInvariants.syncTransactionFromMajor(it) })
        }
    }

    suspend fun updateTransactionSynced(tx: TransactionEntity) {
        dao.updateTransaction(LedgerInvariants.syncTransactionFromMajor(tx))
    }

    suspend fun deleteTransactionAtomic(tx: TransactionEntity) {
        db.withTransaction {
            dao.deleteTransaction(tx)
        }
    }

    suspend fun insertWalletSynced(wallet: WalletEntity): Long =
        dao.insertWallet(LedgerInvariants.syncWalletFromMajor(wallet))

    suspend fun updateWalletSynced(wallet: WalletEntity) {
        dao.updateWallet(LedgerInvariants.syncWalletFromMajor(wallet))
    }

    suspend fun insertBudgetSynced(budget: BudgetEntity): Long =
        dao.insertBudget(LedgerInvariants.syncBudgetFromMajor(budget))

    suspend fun updateBudgetSynced(budget: BudgetEntity) {
        dao.updateBudget(LedgerInvariants.syncBudgetFromMajor(budget))
    }

    suspend fun insertGoalSynced(goal: GoalEntity): Long =
        dao.insertGoal(LedgerInvariants.syncGoalFromMajor(goal))

    suspend fun updateGoalSynced(goal: GoalEntity) {
        dao.updateGoal(LedgerInvariants.syncGoalFromMajor(goal))
    }

    suspend fun loadSqlPeriodTotals(
        fromMillis: Long,
        toMillis: Long,
        walletId: Long? = null
    ): Pair<Double, Double> {
        val (incPaise, expPaise) = if (walletId != null) {
            dao.sumAmountPaiseByTypeForWalletInRange(TxType.INCOME, walletId, fromMillis, toMillis) to
                dao.sumAmountPaiseByTypeForWalletInRange(TxType.EXPENSE, walletId, fromMillis, toMillis)
        } else {
            val wallets = dao.getWalletsOnce()
            val primaryIso = CurrencyCatalog.resolveIsoCode(wallets.firstOrNull()?.currencySymbol ?: "₹")
            val primaryIds = wallets
                .filter { CurrencyCatalog.resolveIsoCode(it.currencySymbol) == primaryIso }
                .map { it.id }
            if (primaryIds.isNotEmpty() && primaryIds.size < wallets.size) {
                dao.sumAmountPaiseByTypeForWalletsInRange(TxType.INCOME, primaryIds, fromMillis, toMillis) to
                    dao.sumAmountPaiseByTypeForWalletsInRange(TxType.EXPENSE, primaryIds, fromMillis, toMillis)
            } else {
                dao.sumAmountPaiseByTypeInRange(TxType.INCOME, fromMillis, toMillis) to
                    dao.sumAmountPaiseByTypeInRange(TxType.EXPENSE, fromMillis, toMillis)
            }
        }
        return Money.fromPaise(incPaise) to Money.fromPaise(expPaise)
    }

    /**
     * Validates and persists a wallet-to-wallet transfer atomically inside a
     * single Room transaction, keeping [TransactionEntity.amount] and
     * [TransactionEntity.amountPaise] synchronized.
     */
    suspend fun recordAtomicTransfer(
        sourceWalletId: Long,
        destinationWalletId: Long,
        categoryId: Long,
        amountPaise: Long,
        title: String,
        note: String = "",
        dateMillis: Long = System.currentTimeMillis()
    ): Result<Long> = runCatching {
        db.withTransaction {
            val wallets = dao.getWalletsOnce()
            val validation = LedgerInvariants.validateTransfer(
                sourceWalletId = sourceWalletId,
                destinationWalletId = destinationWalletId,
                amountPaise = amountPaise,
                knownWalletIds = wallets.map { it.id }.toSet()
            )
            if (validation is LedgerInvariants.TransferValidation.Invalid) {
                throw IllegalArgumentException(validation.reason)
            }
            val tx = TransactionEntity(
                walletId = sourceWalletId,
                toWalletId = destinationWalletId,
                categoryId = categoryId,
                title = Money.sanitizeText(title.ifBlank { "Wallet Transfer" }),
                note = Money.sanitizeText(note),
                amount = Money.fromPaise(amountPaise),
                amountPaise = amountPaise,
                type = TxType.TRANSFER,
                dateMillis = dateMillis,
                isPaid = true
            )
            dao.insertTransaction(tx)
        }
    }

    suspend fun computeWalletBalancesPaise(): Map<Long, MoneyPaise> {
        val wallets = dao.getWalletsOnce()
        val txs = dao.getTransactionsOnce()
        return wallets.associate { w ->
            w.id to LedgerInvariants.computeWalletBalancePaise(w, txs)
        }
    }
}
