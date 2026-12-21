package com.ledgekit.app.widget

import android.content.Context
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.CategoryEntity
import com.ledgekit.app.data.Money
import com.ledgekit.app.data.PendingCapturedNotification
import com.ledgekit.app.data.TransactionEntity
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.UpiNotificationCaptureStore
import com.ledgekit.app.data.WalletEntity
import java.util.Calendar
import java.util.Locale

data class WidgetCommitResult(
    val committedCount: Int,
    val lastTitle: String = "",
    val lastAmountPaise: Long = 0L,
    val currencySymbol: String = "₹"
)

object AutoFetchWidgetCommitHelper {

    fun shortSourceLabel(appLabel: String): String {
        val clean = appLabel.trim()
        return when {
            clean.contains("Google Pay", ignoreCase = true) -> "GPay"
            clean.contains("PhonePe", ignoreCase = true) -> "PhonePe"
            clean.contains("Paytm", ignoreCase = true) -> "Paytm"
            clean.contains("Gmail", ignoreCase = true) -> "Gmail"
            clean.contains("Swiggy", ignoreCase = true) -> "Swiggy"
            clean.contains("BHIM", ignoreCase = true) -> "BHIM"
            clean.contains("HDFC", ignoreCase = true) -> "HDFC"
            clean.contains("ICICI", ignoreCase = true) -> "ICICI"
            clean.contains("SBI", ignoreCase = true) -> "SBI"
            clean.contains("Axis", ignoreCase = true) -> "Axis"
            clean.contains("Kotak", ignoreCase = true) -> "Kotak"
            clean.contains("Pluxee", ignoreCase = true) -> "Pluxee"
            clean.contains("Amazon", ignoreCase = true) -> "Amazon"
            clean.length > 10 -> clean.take(10)
            clean.isBlank() -> "UPI"
            else -> clean
        }
    }

    fun formatRelativeTime(timestampMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diffMin = ((nowMillis - timestampMillis).coerceAtLeast(0L)) / 60_000L
        return when {
            diffMin < 1L -> "Just now"
            diffMin < 60L -> "${diffMin}m ago"
            diffMin < 1_440L -> "${diffMin / 60L}h ago"
            else -> "${diffMin / 1_440L}d ago"
        }
    }

    fun formatAmount(paise: Long, symbol: String = "₹"): String {
        val rupees = paise.coerceAtLeast(0L) / 100.0
        val hasFraction = (paise.coerceAtLeast(0L) % 100L) != 0L
        return if (hasFraction) {
            String.format(Locale.US, "%s%.2f", symbol, rupees)
        } else {
            String.format(Locale.US, "%s%,.0f", symbol, rupees)
        }
    }

    fun pickBestWalletId(
        item: PendingCapturedNotification,
        wallets: List<WalletEntity>
    ): Long? {
        if (wallets.isEmpty()) return null
        val hint = "${item.accountHint} ${item.appLabel} ${item.rawText}".lowercase(Locale.US)
        val matched = wallets.firstOrNull { w ->
            val wName = w.name.lowercase(Locale.US)
            wName.isNotBlank() && (
                hint.contains(wName) ||
                    (wName.contains("hdfc") && hint.contains("hdfc")) ||
                    (wName.contains("icici") && hint.contains("icici")) ||
                    (wName.contains("sbi") && hint.contains("sbi")) ||
                    (wName.contains("axis") && hint.contains("axis")) ||
                    (wName.contains("pluxee") && (hint.contains("pluxee") || hint.contains("sodexo"))) ||
                    (wName.contains("credit") && hint.contains("credit card"))
                )
        }
        return (matched ?: wallets.first()).id
    }

    fun pickBestCategoryId(
        merchant: String,
        rawText: String,
        txType: String,
        categories: List<CategoryEntity>
    ): Long? {
        if (categories.isEmpty()) return null
        val wantIncome = txType == TxType.INCOME
        val pool = categories.filter { it.isIncome == wantIncome }.ifEmpty { categories }
        val text = "$merchant $rawText".lowercase(Locale.US)

        val keywordMap = listOf(
            listOf("swiggy", "zomato", "restaurant", "cafe", "hotel", "bakery", "tea", "coffee", "biryani", "pizza") to listOf("food", "dining", "eating"),
            listOf("instamart", "blinkit", "zepto", "dmart", "bigbasket", "supermarket", "grocery", "mart", "fresh") to listOf("grocer", "supermarket"),
            listOf("petrol", "diesel", "indian oil", "indianoil", "bharat petroleum", "hpcl", "fuel", "shell") to listOf("fuel", "petrol", "transport"),
            listOf("medical", "pharmacy", "apollo", "hospital", "clinic", "doctor", "medplus") to listOf("health", "medical"),
            listOf("electricity", "tangedco", "jio", "airtel", "broadband", "recharge", "bill", "water", "gas") to listOf("bill", "utilit"),
            listOf("amazon", "flipkart", "myntra", "ajio", "mall", "store", "shop") to listOf("shop"),
            listOf("uber", "ola", "rapido", "metro", "irctc", "redbus", "toll", "fastag") to listOf("travel", "transport")
        )

        for ((triggers, targetHints) in keywordMap) {
            if (triggers.any { text.contains(it) }) {
                val hit = pool.firstOrNull { cat ->
                    val name = cat.name.lowercase(Locale.US)
                    targetHints.any { name.contains(it) }
                }
                if (hit != null) return hit.id
            }
        }

        val fallback = pool.firstOrNull { cat ->
            val name = cat.name.lowercase(Locale.US)
            name.contains("other") || name.contains("misc") || name.contains("general")
        }
        return (fallback ?: pool.first()).id
    }

    suspend fun commitPendingItems(
        context: Context,
        items: List<PendingCapturedNotification>,
        overrideTitle: String? = null,
        overrideAmountPaise: Long? = null,
        overrideTxType: String? = null,
        overrideCategoryId: Long? = null,
        overrideWalletId: Long? = null,
        overrideNote: String? = null
    ): WidgetCommitResult {
        if (items.isEmpty()) return WidgetCommitResult(0)
        val appCtx = context.applicationContext
        val dao = AppDatabase.getInstance(appCtx).dao()
        val wallets = dao.getWalletsOnce()
        val categories = dao.getCategoriesOnce()
        if (wallets.isEmpty() || categories.isEmpty()) return WidgetCommitResult(0)

        val defaultSymbol = wallets.first().currencySymbol.ifBlank { "₹" }
        val committedIds = mutableSetOf<String>()
        var lastTitle = ""
        var lastAmountPaise = 0L

        for (item in items) {
            val txType = overrideTxType ?: item.txType
            val walletId = overrideWalletId ?: pickBestWalletId(item, wallets) ?: continue
            val categoryId = overrideCategoryId ?: pickBestCategoryId(
                merchant = overrideTitle ?: item.merchant,
                rawText = item.rawText,
                txType = txType,
                categories = categories
            ) ?: continue
            val amountPaise = (overrideAmountPaise ?: item.amountPaise).coerceAtLeast(1L)
            val title = (overrideTitle ?: item.merchant).trim().ifBlank { "${item.appLabel} Payment" }
            val noteText = overrideNote?.trim().orEmpty().ifBlank {
                buildString {
                    append("Auto-fetched via ")
                    append(item.appLabel)
                    if (item.referenceId.isNotBlank()) {
                        append(" · Ref ")
                        append(item.referenceId)
                    }
                }
            }

            val tx = TransactionEntity(
                id = 0L,
                walletId = walletId,
                toWalletId = null,
                categoryId = categoryId,
                title = title,
                note = noteText,
                amount = Money.fromPaise(amountPaise),
                type = txType,
                dateMillis = item.timestampMillis,
                isPaid = true,
                isRecurring = false,
                recurringDays = 30,
                sourceOrderId = "autofetch_${item.id}",
                recurringAnchorDay = null,
                amountPaise = amountPaise
            )
            dao.insertTransaction(tx)
            committedIds.add(item.id)
            lastTitle = title
            lastAmountPaise = amountPaise
        }

        if (committedIds.isNotEmpty()) {
            UpiNotificationCaptureStore.removeByIds(appCtx, committedIds)
            refreshQuickAddTotals(appCtx, defaultSymbol)
            AutoFetchInboxWidgetProvider.refreshAll(appCtx)
        }

        return WidgetCommitResult(
            committedCount = committedIds.size,
            lastTitle = lastTitle,
            lastAmountPaise = lastAmountPaise,
            currencySymbol = defaultSymbol
        )
    }

    private suspend fun refreshQuickAddTotals(context: Context, currencySymbol: String) {
        val dao = AppDatabase.getInstance(context).dao()
        val now = Calendar.getInstance()
        val startOfDay = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val startOfMonth = (now.clone() as Calendar).apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfDay = System.currentTimeMillis() + 86_400_000L

        val monthTxs = dao.getTransactionsInRangeOnce(startOfMonth, endOfDay)
            .filter { it.type == TxType.EXPENSE }
        val monthPaise = monthTxs.sumOf { it.amountPaise }
        val todayPaise = monthTxs.filter { it.dateMillis >= startOfDay }.sumOf { it.amountPaise }

        val dueBillsCount = runCatching {
            val secDao = AppDatabase.getInstance(context).secondaryDao()
            secDao.getRecurringBills().count { !it.isPaused && it.nextDueMillis <= endOfDay }
        }.getOrDefault(0)

        LedgeKitWidgetProvider.updateSnapshotPaiseAndRefresh(
            context = context,
            todaySpendPaise = todayPaise,
            monthSpendPaise = monthPaise,
            dueBillsCount = dueBillsCount,
            currencySymbol = currencySymbol
        )
    }
}
