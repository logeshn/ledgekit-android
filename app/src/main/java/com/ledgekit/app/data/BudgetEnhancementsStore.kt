package com.ledgekit.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId

/**
 * Per-category spending cap nested inside a parent [BudgetEntity].
 * Stored in app-private SharedPreferences so zero Room schema migration is needed.
 */
data class CategorySubLimit(
    val budgetId: Long,
    val categoryId: Long,
    val limitPaise: Long
)

data class CategorySubLimitProgress(
    val subLimit: CategorySubLimit,
    val categoryName: String,
    val categoryEmoji: String,
    val spentPaise: Long
) {
    val ratio: Float
        get() = if (subLimit.limitPaise <= 0L) 0f
        else (spentPaise.toDouble() / subLimit.limitPaise.toDouble()).toFloat().coerceIn(0f, 1f)

    val isOver: Boolean get() = spentPaise > subLimit.limitPaise
}

/**
 * Manages two Cashew-inspired budget enhancements with zero Room schema changes:
 * 1. Portable `#nobudget` transaction exclusion tag (respected by [BudgetRolloverEngine] & [LedgerQueries]).
 * 2. Per-category sub-limits inside any budget.
 */
object BudgetEnhancementsStore {

    const val NO_BUDGET_TAG = "nobudget"

    private const val PREFS_NAME = "ledgekit_budget_enhancements"
    private const val KEY_SUB_LIMITS = "category_sub_limits_v1"

    private val subLimitsState = MutableStateFlow<List<CategorySubLimit>>(emptyList())
    @Volatile
    private var loaded = false

    fun isExcludedFromBudget(note: String): Boolean {
        if (note.isBlank()) return false
        return NO_BUDGET_TAG in TransactionTagEngine.extractTags(note)
    }

    fun isExcludedFromBudget(tx: TransactionEntity): Boolean = isExcludedFromBudget(tx.note)

    fun setBudgetExcluded(note: String, excluded: Boolean): String {
        return if (excluded) {
            TransactionTagEngine.appendTag(note, NO_BUDGET_TAG)
        } else {
            TransactionTagEngine.removeTag(note, NO_BUDGET_TAG)
        }
    }

    fun toggleBudgetExcluded(note: String): String =
        setBudgetExcluded(note, excluded = !isExcludedFromBudget(note))

    fun subLimitsFlow(context: Context): StateFlow<List<CategorySubLimit>> {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    subLimitsState.value = readSubLimits(context)
                    loaded = true
                }
            }
        }
        return subLimitsState.asStateFlow()
    }

    fun setSubLimit(context: Context, budgetId: Long, categoryId: Long, limitPaise: Long) {
        if (limitPaise <= 0L) {
            removeSubLimit(context, budgetId, categoryId)
            return
        }
        val current = subLimitsFlow(context).value.filterNot {
            it.budgetId == budgetId && it.categoryId == categoryId
        }
        val updated = current + CategorySubLimit(budgetId = budgetId, categoryId = categoryId, limitPaise = limitPaise)
        persistSubLimits(context, updated)
    }

    fun removeSubLimit(context: Context, budgetId: Long, categoryId: Long) {
        val updated = subLimitsFlow(context).value.filterNot {
            it.budgetId == budgetId && it.categoryId == categoryId
        }
        persistSubLimits(context, updated)
    }

    fun computeSubLimitProgress(
        budget: BudgetEntity,
        subLimits: List<CategorySubLimit>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
        wallets: List<WalletEntity>,
        selectedWalletId: Long?,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): List<CategorySubLimitProgress> {
        val forBudget = subLimits.filter { it.budgetId == budget.id }
        if (forBudget.isEmpty()) return emptyList()

        val catById = categories.associateBy { it.id }
        return forBudget.mapNotNull { sub ->
            val cat = catById[sub.categoryId] ?: return@mapNotNull null
            val virtualBudget = budget.copy(categoryId = sub.categoryId, limitAmountPaise = sub.limitPaise)
            val spent = LedgerQueries.budgetSpentPaise(
                budget = virtualBudget,
                transactions = transactions,
                categories = categories,
                wallets = wallets,
                selectedWalletId = selectedWalletId,
                nowMillis = nowMillis,
                zoneId = zoneId
            )
            CategorySubLimitProgress(
                subLimit = sub,
                categoryName = cat.name,
                categoryEmoji = CategoryEmojiHelper.resolveEmoji(cat.name, cat.iconKey),
                spentPaise = spent
            )
        }.sortedByDescending { it.ratio }
    }

    internal fun serializeSubLimits(list: List<CategorySubLimit>): String {
        val arr = JSONArray()
        for (item in list) {
            arr.put(
                JSONObject().apply {
                    put("budgetId", item.budgetId)
                    put("categoryId", item.categoryId)
                    put("limitPaise", item.limitPaise)
                }
            )
        }
        return arr.toString()
    }

    internal fun deserializeSubLimits(raw: String?): List<CategorySubLimit> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val bId = obj.optLong("budgetId", -1L)
                    val cId = obj.optLong("categoryId", -1L)
                    val lim = obj.optLong("limitPaise", 0L)
                    if (bId > 0L && cId > 0L && lim > 0L) {
                        add(CategorySubLimit(budgetId = bId, categoryId = cId, limitPaise = lim))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun readSubLimits(context: Context): List<CategorySubLimit> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return deserializeSubLimits(prefs.getString(KEY_SUB_LIMITS, null))
    }

    private fun persistSubLimits(context: Context, list: List<CategorySubLimit>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SUB_LIMITS, serializeSubLimits(list)).apply()
        subLimitsState.value = list
        loaded = true
    }
}
