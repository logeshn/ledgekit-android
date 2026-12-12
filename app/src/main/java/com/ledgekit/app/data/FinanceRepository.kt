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

    suspend fun insertTransactionSynced(tx: TransactionEntity): Long {
        val synced = LedgerInvariants.synchronizeTransactionAmounts(tx)
        return dao.insertTransaction(synced)
    }

    suspend fun updateTransactionSynced(tx: TransactionEntity) {
        val synced = LedgerInvariants.synchronizeTransactionAmounts(tx)
        dao.updateTransaction(synced)
    }

    suspend fun deleteTransactionAtomic(tx: TransactionEntity) {
        db.withTransaction {
            dao.deleteTransaction(tx)
        }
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
