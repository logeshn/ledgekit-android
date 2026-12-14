package com.ledgekit.app.data

import androidx.paging.PagingSource
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM wallets ORDER BY id ASC")
    fun observeWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY id ASC")
    suspend fun getWalletsOnce(): List<WalletEntity>

    @Upsert
    suspend fun insertWallet(wallet: WalletEntity): Long

    @Update
    suspend fun updateWallet(wallet: WalletEntity)

    @Query("DELETE FROM wallets WHERE id = :id")
    suspend fun deleteWalletById(id: Long)

    @Query("DELETE FROM wallets")
    suspend fun clearWallets()

    @Query("SELECT * FROM categories ORDER BY isIncome ASC, parentCategoryId ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getCategoriesOnce(): List<CategoryEntity>

    @Upsert
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    @Query("UPDATE transactions SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun reassignTransactionsCategory(fromCategoryId: Long, toCategoryId: Long)

    @Query("UPDATE categories SET parentCategoryId = :toCategoryId WHERE parentCategoryId = :fromCategoryId")
    suspend fun reassignSubcategoriesParent(fromCategoryId: Long, toCategoryId: Long)

    @Query("UPDATE budgets SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun reassignBudgetsCategory(fromCategoryId: Long, toCategoryId: Long)

    @Query("UPDATE associated_titles SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun reassignAssociatedTitlesCategory(fromCategoryId: Long, toCategoryId: Long)

    @Query("DELETE FROM categories")
    suspend fun clearCategories()

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC")
    fun observeTransactions(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateMillis DESC")
    suspend fun getTransactionsOnce(): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE dateMillis >= :fromMillis AND dateMillis <= :toMillis " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    suspend fun getTransactionsInRangeOnce(fromMillis: Long, toMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionByIdOnce(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE sourceOrderId IS NOT NULL AND sourceOrderId != '' ORDER BY dateMillis DESC")
    suspend fun getOrderVaultLinkedTransactionsOnce(): List<TransactionEntity>

    @Query("SELECT note FROM transactions WHERE note LIKE '%[bill-ref:%'")
    suspend fun getBillRefNotesOnce(): List<String>


    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :catId")
    suspend fun countTransactionsForCategory(catId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactions(txs: List<TransactionEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionsIgnoreConflicts(txs: List<TransactionEntity>)

    @Update
    suspend fun updateTransaction(tx: TransactionEntity)

    @Update
    suspend fun updateTransactions(txs: List<TransactionEntity>)

    @Delete
    suspend fun deleteTransaction(tx: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteTransactionsByIds(ids: List<Long>)

    @Query("UPDATE transactions SET categoryId = :categoryId WHERE id IN (:ids)")
    suspend fun bulkUpdateCategoryForTransactions(ids: List<Long>, categoryId: Long)

    @Query("UPDATE transactions SET walletId = :walletId WHERE id IN (:ids)")
    suspend fun bulkUpdateWalletForTransactions(ids: List<Long>, walletId: Long)

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    // --- Scale-ready queries (indexed, bounded, aggregated in SQL) ---

    @Query(
        "SELECT * FROM transactions WHERE dateMillis >= :fromMillis AND dateMillis < :toMillis " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    fun observeTransactionsInRange(fromMillis: Long, toMillis: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE walletId = :walletId " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    fun observeTransactionsForWallet(walletId: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE dateMillis >= :fromMillis AND dateMillis < :toMillis " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    fun pagingTransactionsInRange(
        fromMillis: Long,
        toMillis: Long
    ): PagingSource<Int, TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE walletId = :walletId OR toWalletId = :walletId " +
            "ORDER BY dateMillis DESC, id DESC"
    )
    fun pagingTransactionsForWallet(walletId: Long): PagingSource<Int, TransactionEntity>

    @Query(
        "SELECT * FROM transactions ORDER BY dateMillis DESC, id DESC"
    )
    fun pagingTransactionsAll(): PagingSource<Int, TransactionEntity>

    @Query(
        "SELECT COALESCE(SUM(amount), 0.0) FROM transactions " +
            "WHERE isPaid = 1 AND type = :type AND dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun sumAmountByTypeInRange(type: String, fromMillis: Long, toMillis: Long): Double

    @Query(
        "SELECT COALESCE(SUM(amount), 0.0) FROM transactions " +
            "WHERE isPaid = 1 AND type = :type AND walletId = :walletId " +
            "AND dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun sumAmountByTypeForWalletInRange(
        type: String,
        walletId: Long,
        fromMillis: Long,
        toMillis: Long
    ): Double

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN amountPaise != 0 THEN amountPaise ELSE CAST(ROUND(amount * 100.0) AS INTEGER) END), 0) " +
            "FROM transactions WHERE isPaid = 1 AND type = :type AND dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun sumAmountPaiseByTypeInRange(type: String, fromMillis: Long, toMillis: Long): Long

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN amountPaise != 0 THEN amountPaise ELSE CAST(ROUND(amount * 100.0) AS INTEGER) END), 0) " +
            "FROM transactions WHERE isPaid = 1 AND type = :type AND walletId = :walletId " +
            "AND dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun sumAmountPaiseByTypeForWalletInRange(
        type: String,
        walletId: Long,
        fromMillis: Long,
        toMillis: Long
    ): Long

    @Query(
        "SELECT COALESCE(SUM(CASE WHEN amountPaise != 0 THEN amountPaise ELSE CAST(ROUND(amount * 100.0) AS INTEGER) END), 0) " +
            "FROM transactions WHERE isPaid = 1 AND type = :type AND walletId IN (:walletIds) " +
            "AND dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun sumAmountPaiseByTypeForWalletsInRange(
        type: String,
        walletIds: List<Long>,
        fromMillis: Long,
        toMillis: Long
    ): Long

    @Query(
        "SELECT categoryId AS categoryId, COALESCE(SUM(amount), 0.0) AS total " +
            "FROM transactions WHERE isPaid = 1 AND type = 'EXPENSE' " +
            "AND dateMillis >= :fromMillis AND dateMillis < :toMillis " +
            "GROUP BY categoryId ORDER BY total DESC"
    )
    suspend fun expenseTotalsByCategoryInRange(
        fromMillis: Long,
        toMillis: Long
    ): List<CategoryTotalRow>

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE walletId = :walletId OR toWalletId = :walletId"
    )
    suspend fun countTransactionsForWallet(walletId: Long): Int

    @Query(
        "SELECT COUNT(*) FROM transactions WHERE dateMillis >= :fromMillis AND dateMillis < :toMillis"
    )
    suspend fun countTransactionsInRange(fromMillis: Long, toMillis: Long): Int

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    suspend fun getBudgetsOnce(): List<BudgetEntity>

    @Upsert
    suspend fun insertBudget(budget: BudgetEntity): Long

    @Update
    suspend fun updateBudget(budget: BudgetEntity)

    @Delete
    suspend fun deleteBudget(budget: BudgetEntity)

    @Query("DELETE FROM budgets")
    suspend fun clearBudgets()

    @Query("SELECT * FROM goals ORDER BY id ASC")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY id ASC")
    suspend fun getGoalsOnce(): List<GoalEntity>

    @Upsert
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Delete
    suspend fun deleteGoal(goal: GoalEntity)

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    @Query("SELECT * FROM associated_titles ORDER BY id ASC")
    fun observeAssociatedTitles(): Flow<List<AssociatedTitleEntity>>

    @Query("SELECT * FROM associated_titles ORDER BY id ASC")
    suspend fun getAssociatedTitlesOnce(): List<AssociatedTitleEntity>

    @Upsert
    suspend fun insertAssociatedTitles(items: List<AssociatedTitleEntity>)

    @Upsert
    suspend fun insertAssociatedTitle(item: AssociatedTitleEntity): Long

    @Query("DELETE FROM associated_titles WHERE id = :id")
    suspend fun deleteAssociatedTitleById(id: Long)

    @Query("DELETE FROM associated_titles")
    suspend fun clearAssociatedTitles()

    // --- vault_orders (OrderVault persistence, migrated from SharedPreferences JSON) ---

    @Query("SELECT * FROM vault_orders ORDER BY dateMillis DESC, canonicalId ASC")
    fun observeVaultOrders(): Flow<List<VaultOrderEntity>>

    @Query("SELECT * FROM vault_orders ORDER BY dateMillis DESC, canonicalId ASC")
    suspend fun getVaultOrdersOnce(): List<VaultOrderEntity>

    @Query("SELECT * FROM vault_orders WHERE platform = :platform ORDER BY dateMillis DESC, canonicalId ASC")
    suspend fun getVaultOrdersForPlatformOnce(platform: String): List<VaultOrderEntity>

    @Query("SELECT * FROM vault_orders ORDER BY dateMillis DESC, canonicalId ASC")
    fun pagingVaultOrdersAll(): PagingSource<Int, VaultOrderEntity>

    @Query("SELECT * FROM vault_orders WHERE platform = :platform ORDER BY dateMillis DESC, canonicalId ASC")
    fun pagingVaultOrdersForPlatform(platform: String): PagingSource<Int, VaultOrderEntity>

    @Query("SELECT COUNT(*) FROM vault_orders")
    suspend fun countVaultOrders(): Int

    @Query("SELECT COALESCE(SUM(amountPaise), 0) FROM vault_orders")
    suspend fun sumVaultOrdersPaise(): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVaultOrders(orders: List<VaultOrderEntity>)

    @Upsert
    suspend fun upsertVaultOrder(order: VaultOrderEntity)

    @Query("DELETE FROM transactions WHERE sourceOrderId IN (:sourceOrderIds)")
    suspend fun deleteTransactionsBySourceOrderIds(sourceOrderIds: List<String>)

    @Query("SELECT * FROM vault_orders WHERE canonicalId IN (:ids)")
    suspend fun getVaultOrdersByIds(ids: List<String>): List<VaultOrderEntity>

    @Upsert
    suspend fun upsertVaultOrders(orders: List<VaultOrderEntity>)


    @Query("DELETE FROM vault_orders WHERE canonicalId IN (:ids)")
    suspend fun deleteVaultOrdersByIds(ids: List<String>)

    @Query("DELETE FROM vault_orders")
    suspend fun clearVaultOrders()

    /**
     * Atomic replace of the entire vault order set. Single transaction
     * so the Flow only emits once (not empty-then-populated).
     */
    @Transaction
    suspend fun replaceAllVaultOrders(orders: List<VaultOrderEntity>) {
        clearVaultOrders()
        if (orders.isNotEmpty()) insertVaultOrders(orders)
    }
}

data class CategoryTotalRow(val categoryId: Long, val total: Double)
