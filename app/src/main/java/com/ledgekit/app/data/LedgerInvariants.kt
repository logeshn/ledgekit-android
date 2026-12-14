package com.ledgekit.app.data

/**
 * Pure domain invariants for LedgeKit's financial ledger.
 *
 * Keeps transfer validation, exact minor-unit wallet balance reconciliation,
 * and double-entry conservation rules testable in pure JVM unit tests with
 * zero Android framework dependencies.
 */
object LedgerInvariants {

    sealed class TransferValidation {
        data object Valid : TransferValidation()
        data class Invalid(val reason: String) : TransferValidation()
    }

    fun validateTransfer(
        sourceWalletId: Long,
        destinationWalletId: Long,
        amountPaise: Long,
        knownWalletIds: Set<Long>
    ): TransferValidation {
        if (sourceWalletId == destinationWalletId) {
            return TransferValidation.Invalid("Source and destination wallets must be different.")
        }
        if (sourceWalletId !in knownWalletIds) {
            return TransferValidation.Invalid("Source wallet does not exist.")
        }
        if (destinationWalletId !in knownWalletIds) {
            return TransferValidation.Invalid("Destination wallet does not exist.")
        }
        if (amountPaise <= 0L) {
            return TransferValidation.Invalid("Transfer amount must be greater than zero.")
        }
        if (amountPaise > MoneyPaise.MAX_MINOR_UNITS) {
            return TransferValidation.Invalid("Transfer amount exceeds supported maximum.")
        }
        return TransferValidation.Valid
    }

    /**
     * Exact integer-paise balance for a single wallet:
     * opening + paid income + paid borrowed + incoming transfers
     * - paid expense - paid lent - outgoing transfers.
     */
    fun computeWalletBalancePaise(
        wallet: WalletEntity,
        transactions: List<TransactionEntity>,
        nowMillis: Long? = null,
        zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): MoneyPaise {
        var balance = wallet.effectiveInitialBalancePaise
        for (tx in transactions) {
            if (!tx.isPaid) continue
            if (nowMillis != null && !LedgerQueries.isCounted(tx, nowMillis, zoneId)) continue
            val amt = tx.effectiveAmountPaise
            when (tx.type) {
                TxType.INCOME, TxType.BORROWED -> {
                    if (tx.walletId == wallet.id) balance += amt
                }
                TxType.EXPENSE, TxType.LENT -> {
                    if (tx.walletId == wallet.id) balance -= amt
                }
                TxType.TRANSFER -> {
                    if (tx.walletId == wallet.id) balance -= amt
                    if (tx.toWalletId == wallet.id) balance += amt
                }
            }
        }
        return MoneyPaise(balance)
    }

    /**
     * Computes net sum across all wallets. Because every valid TRANSFER debits
     * sourceWalletId and credits toWalletId by the exact same minor-unit amount,
     * transfers always cancel to 0 across the total ledger (conservation law).
     */
    fun computeTotalLedgerBalancePaise(
        wallets: List<WalletEntity>,
        transactions: List<TransactionEntity>,
        nowMillis: Long? = null,
        zoneId: java.time.ZoneId = java.time.ZoneId.systemDefault()
    ): MoneyPaise {
        var total = 0L
        for (w in wallets) {
            total += computeWalletBalancePaise(w, transactions, nowMillis, zoneId).minorUnits
        }
        return MoneyPaise(total)
    }

    /**
     * Ensures [TransactionEntity.amount] and [TransactionEntity.amountPaise]
     * are always synchronized on write.
     */
    fun synchronizeTransactionAmounts(tx: TransactionEntity): TransactionEntity {
        val paise = if (tx.amountPaise != 0L || tx.amount == 0.0) {
            tx.amountPaise
        } else {
            Money.toPaise(tx.amount)
        }
        val cleanMajor = Money.fromPaise(paise)
        return tx.copy(amount = cleanMajor, amountPaise = paise)
    }

    /**
     * Authoritatively synchronizes [TransactionEntity.amountPaise] from the edited
     * major-unit [TransactionEntity.amount]. Use this on UI edits, creates, and
     * imports so a previously non-zero [TransactionEntity.amountPaise] never goes stale.
     */
    fun syncTransactionFromMajor(tx: TransactionEntity): TransactionEntity {
        val clean = Money.sanitize(tx.amount).coerceAtLeast(0.0)
        return tx.copy(
            amount = clean,
            amountPaise = Money.toPaise(clean),
            title = Money.sanitizeText(tx.title),
            note = Money.sanitizeText(tx.note)
        )
    }

    /**
     * Authoritatively synchronizes [WalletEntity.initialBalancePaise] from
     * [WalletEntity.initialBalance] on wallet creation, edit, or import.
     */
    fun syncWalletFromMajor(wallet: WalletEntity): WalletEntity {
        val clean = Money.sanitize(wallet.initialBalance)
        return wallet.copy(
            initialBalance = clean,
            initialBalancePaise = Money.toPaise(clean)
        )
    }

    /**
     * Authoritatively synchronizes [BudgetEntity.limitAmountPaise] from
     * [BudgetEntity.limitAmount] on budget creation, edit, or import.
     */
    fun syncBudgetFromMajor(budget: BudgetEntity): BudgetEntity {
        val clean = Money.sanitize(budget.limitAmount).coerceAtLeast(0.0)
        return budget.copy(
            limitAmount = clean,
            limitAmountPaise = Money.toPaise(clean)
        )
    }

    /**
     * Authoritatively synchronizes [GoalEntity.targetAmountPaise] and
     * [GoalEntity.savedAmountPaise] from major-unit amounts on creation, edit, or contribution.
     */
    fun syncGoalFromMajor(goal: GoalEntity): GoalEntity {
        val cleanTarget = Money.sanitize(goal.targetAmount.coerceAtLeast(0.0))
        val cleanSaved = Money.sanitize(goal.savedAmount.coerceAtLeast(0.0))
        return goal.copy(
            targetAmount = cleanTarget,
            targetAmountPaise = Money.toPaise(cleanTarget),
            savedAmount = cleanSaved,
            savedAmountPaise = Money.toPaise(cleanSaved)
        )
    }

    /**
     * Deterministic idempotency tag for preventing duplicate transfer submission
     * on rapid double-tap or retry.
     */
    fun buildTransferIdempotencyKey(
        sourceWalletId: Long,
        destinationWalletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        clientNonce: String
    ): String = "xfer:${sourceWalletId}:${destinationWalletId}:${amountPaise}:${dateMillis}:${clientNonce.trim()}"
}
