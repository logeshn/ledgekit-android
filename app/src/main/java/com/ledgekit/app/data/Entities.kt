package com.ledgekit.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object TxType {
    const val EXPENSE = "EXPENSE"
    const val INCOME = "INCOME"
    const val TRANSFER = "TRANSFER"
    const val BORROWED = "BORROWED"
    const val LENT = "LENT"
}

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currencySymbol: String = "₹",
    val initialBalance: Double = 0.0,
    val colorHex: Long = 0xFF6366F1
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["parentCategoryId"]), Index(value = ["isIncome"])]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val parentCategoryId: Long? = null,
    val iconKey: String = "category",
    val colorHex: Long = 0xFFEF4444,
    val isIncome: Boolean = false
)

@Entity(
    tableName = "transactions",
    indices = [
        Index(value = ["sourceOrderId"], unique = true),
        Index(value = ["walletId"]),
        Index(value = ["toWalletId"]),
        Index(value = ["categoryId"]),
        Index(value = ["dateMillis"]),
        Index(value = ["type"]),
        Index(value = ["walletId", "dateMillis"]),
        Index(value = ["categoryId", "dateMillis"]),
        Index(value = ["type", "dateMillis"])
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long,
    val title: String,
    val note: String = "",
    val amount: Double,
    val type: String = TxType.EXPENSE,
    val dateMillis: Long = System.currentTimeMillis(),
    val isPaid: Boolean = true,
    val isRecurring: Boolean = false,
    val recurringDays: Int = 30,
    val sourceOrderId: String? = null
)

@Entity(
    tableName = "budgets",
    indices = [Index(value = ["categoryId"]), Index(value = ["walletId"])]
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val limitAmount: Double,
    val categoryId: Long? = null,
    val colorHex: Long = 0xFF10B981,
    val periodDays: Int = 30,
    val walletId: Long? = null
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetAmount: Double,
    val savedAmount: Double = 0.0,
    val colorHex: Long = 0xFF3B82F6
)

@Entity(
    tableName = "associated_titles",
    indices = [Index(value = ["categoryId"]), Index(value = ["title"])]
)
data class AssociatedTitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val categoryId: Long,
    val isExactMatch: Boolean = false
)
