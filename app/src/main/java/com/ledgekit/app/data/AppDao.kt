package com.ledgekit.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM wallets ORDER BY id ASC")
    fun observeWallets(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY id ASC")
    suspend fun getWalletsOnce(): List<WalletEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Update
    suspend fun updateCategory(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    @Query("UPDATE transactions SET categoryId = :toCategoryId WHERE categoryId = :fromCategoryId")
    suspend fun reassignCategory(fromCategoryId: Long, toCategoryId: Long)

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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransaction(tx: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactions(txs: List<TransactionEntity>)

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

    @Query("DELETE FROM transactions")
    suspend fun clearTransactions()

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    fun observeBudgets(): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets ORDER BY id ASC")
    suspend fun getBudgetsOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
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

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssociatedTitles(items: List<AssociatedTitleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAssociatedTitle(item: AssociatedTitleEntity): Long

    @Query("DELETE FROM associated_titles WHERE id = :id")
    suspend fun deleteAssociatedTitleById(id: Long)

    @Query("DELETE FROM associated_titles")
    suspend fun clearAssociatedTitles()
}
