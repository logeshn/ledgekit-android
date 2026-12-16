package com.ledgekit.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Ignore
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
data class WalletEntity @Ignore constructor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currencySymbol: String = "₹",
    @Ignore val initialBalance: Double = 0.0,
    val colorHex: Long = 0xFF6366F1,
    val initialBalancePaise: Long = Money.toPaise(initialBalance)
) {
    constructor(
        id: Long,
        name: String,
        currencySymbol: String,
        colorHex: Long,
        initialBalancePaise: Long
    ) : this(
        id = id,
        name = name,
        currencySymbol = currencySymbol,
        initialBalance = Money.fromPaise(initialBalancePaise),
        colorHex = colorHex,
        initialBalancePaise = initialBalancePaise
    )
}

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
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["toWalletId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["sourceOrderId"], unique = true),
        Index(value = ["walletId"]),
        Index(value = ["toWalletId"]),
        Index(value = ["categoryId"]),
        Index(value = ["dateMillis"]),
        Index(value = ["type"]),
        Index(value = ["walletId", "dateMillis"]),
        Index(value = ["categoryId", "dateMillis"]),
        Index(value = ["type", "dateMillis"]),
        Index(value = ["walletId", "type", "dateMillis"])
    ]
)
data class TransactionEntity @Ignore constructor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val walletId: Long,
    val toWalletId: Long? = null,
    val categoryId: Long,
    val title: String,
    val note: String = "",
    @Ignore val amount: Double,
    val type: String = TxType.EXPENSE,
    val dateMillis: Long = System.currentTimeMillis(),
    val isPaid: Boolean = true,
    val isRecurring: Boolean = false,
    val recurringDays: Int = 30,
    val sourceOrderId: String? = null,
    val recurringAnchorDay: Int? = null,
    val amountPaise: Long = Money.toPaise(amount)
) {
    constructor(
        id: Long,
        walletId: Long,
        toWalletId: Long?,
        categoryId: Long,
        title: String,
        note: String,
        type: String,
        dateMillis: Long,
        isPaid: Boolean,
        isRecurring: Boolean,
        recurringDays: Int,
        sourceOrderId: String?,
        recurringAnchorDay: Int?,
        amountPaise: Long
    ) : this(
        id = id,
        walletId = walletId,
        toWalletId = toWalletId,
        categoryId = categoryId,
        title = title,
        note = note,
        amount = Money.fromPaise(amountPaise),
        type = type,
        dateMillis = dateMillis,
        isPaid = isPaid,
        isRecurring = isRecurring,
        recurringDays = recurringDays,
        sourceOrderId = sourceOrderId,
        recurringAnchorDay = recurringAnchorDay,
        amountPaise = amountPaise
    )
}

@Entity(
    tableName = "budgets",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index(value = ["categoryId"]), Index(value = ["walletId"])]
)
data class BudgetEntity @Ignore constructor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @Ignore val limitAmount: Double,
    val categoryId: Long? = null,
    val colorHex: Long = 0xFF10B981,
    val periodDays: Int = 30,
    val walletId: Long? = null,
    val limitAmountPaise: Long = Money.toPaise(limitAmount)
) {
    constructor(
        id: Long,
        name: String,
        categoryId: Long?,
        colorHex: Long,
        periodDays: Int,
        walletId: Long?,
        limitAmountPaise: Long
    ) : this(
        id = id,
        name = name,
        limitAmount = Money.fromPaise(limitAmountPaise),
        categoryId = categoryId,
        colorHex = colorHex,
        periodDays = periodDays,
        walletId = walletId,
        limitAmountPaise = limitAmountPaise
    )
}

@Entity(tableName = "goals")
data class GoalEntity @Ignore constructor(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @Ignore val targetAmount: Double,
    @Ignore val savedAmount: Double = 0.0,
    val colorHex: Long = 0xFF3B82F6,
    val targetAmountPaise: Long = Money.toPaise(targetAmount),
    val savedAmountPaise: Long = Money.toPaise(savedAmount)
) {
    constructor(
        id: Long,
        name: String,
        colorHex: Long,
        targetAmountPaise: Long,
        savedAmountPaise: Long
    ) : this(
        id = id,
        name = name,
        targetAmount = Money.fromPaise(targetAmountPaise),
        savedAmount = Money.fromPaise(savedAmountPaise),
        colorHex = colorHex,
        targetAmountPaise = targetAmountPaise,
        savedAmountPaise = savedAmountPaise
    )
}

@Entity(
    tableName = "associated_titles",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["categoryId"]), Index(value = ["title"])]
)
data class AssociatedTitleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val categoryId: Long,
    val isExactMatch: Boolean = false
)

/**
 * Persisted food/grocery order captured via the OrderVault WebView bridge.
 * Previously the entire list was serialized as a single JSON blob in
 * SharedPreferences (TransactionTooLargeException at ~1k orders, slow
 * main-thread reads). Moving to Room gives us indexed lookups, Paging
 * support, and reliable bulk I/O.
 */
@Entity(
    tableName = "vault_orders",
    indices = [
        Index(value = ["platform"]),
        Index(value = ["dateMillis"]),
        Index(value = ["platform", "dateMillis"]),
        Index(value = ["status"])
    ]
)
data class VaultOrderEntity(
    /** Canonical (platform-normalized) order ID — primary key. */
    @PrimaryKey val canonicalId: String,
    val rawId: String,
    val platform: String,
    val restaurant: String,
    val amountPaise: Long,
    val dateMillis: Long,
    val itemsSummary: String = "",
    val status: String = "Delivered",
    val district: String = "",
    val hasValidDate: Boolean = true,
    val hasTimeComponent: Boolean = true,
    /** When this row was first captured locally (for sync UX). */
    val capturedAtMillis: Long = System.currentTimeMillis()
)

// Exact minor-unit (paise) accessors that gracefully fall back to Double during transition.
val WalletEntity.effectiveInitialBalancePaise: Long
    get() = if (initialBalancePaise != 0L || initialBalance == 0.0) initialBalancePaise else Money.toPaise(initialBalance)

val TransactionEntity.effectiveAmountPaise: Long
    get() = if (amountPaise != 0L || amount == 0.0) amountPaise else Money.toPaise(amount)

val BudgetEntity.effectiveLimitAmountPaise: Long
    get() = if (limitAmountPaise != 0L || limitAmount == 0.0) limitAmountPaise else Money.toPaise(limitAmount)

val GoalEntity.effectiveTargetAmountPaise: Long
    get() = if (targetAmountPaise != 0L || targetAmount == 0.0) targetAmountPaise else Money.toPaise(targetAmount)

val GoalEntity.effectiveSavedAmountPaise: Long
    get() = if (savedAmountPaise != 0L || savedAmount == 0.0) savedAmountPaise else Money.toPaise(savedAmount)
