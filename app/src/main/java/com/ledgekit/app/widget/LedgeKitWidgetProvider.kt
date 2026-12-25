package com.ledgekit.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import com.ledgekit.app.data.Money
import java.util.Locale

class LedgeKitWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "com.ledgekit.app.WIDGET_ACTION"
        const val ACTION_ADD_EXPENSE = "add_expense"
        const val ACTION_SCAN_ODOMETER = "scan_odometer"
        const val ACTION_OPEN_BILLS = "open_bills"
        const val ACTION_OPEN_SPLITS = "open_splits"

        private const val PREFS_NAME = "ledgekit_widget_snapshot"
        private const val KEY_TODAY_SPEND_PAISE = "today_spend_paise"
        private const val KEY_MONTH_SPEND_PAISE = "month_spend_paise"
        private const val KEY_CURRENCY_SYMBOL = "currency_symbol"
        private const val KEY_DUE_BILLS_COUNT = "due_bills_count"
        // Legacy keys cleaned up on write
        private const val LEGACY_KEY_TODAY_SPEND = "today_spend"
        private const val LEGACY_KEY_MONTH_SPEND = "month_spend"

        fun updateSnapshotAndRefresh(
            context: Context,
            todaySpend: Double,
            monthSpend: Double,
            dueBillsCount: Int,
            currencySymbol: String = "₹"
        ) {
            updateSnapshotPaiseAndRefresh(
                context = context,
                todaySpendPaise = Money.toPaise(todaySpend),
                monthSpendPaise = Money.toPaise(monthSpend),
                dueBillsCount = dueBillsCount,
                currencySymbol = currencySymbol
            )
        }

        fun updateSnapshotPaiseAndRefresh(
            context: Context,
            todaySpendPaise: Long,
            monthSpendPaise: Long,
            dueBillsCount: Int,
            currencySymbol: String = "₹"
        ) {
            val cleanSymbol = currencySymbol.trim().ifBlank { "₹" }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_TODAY_SPEND_PAISE, todaySpendPaise.coerceAtLeast(0L))
                .putLong(KEY_MONTH_SPEND_PAISE, monthSpendPaise.coerceAtLeast(0L))
                .putString(KEY_CURRENCY_SYMBOL, cleanSymbol)
                .putInt(KEY_DUE_BILLS_COUNT, dueBillsCount.coerceAtLeast(0))
                .remove(LEGACY_KEY_TODAY_SPEND)
                .remove(LEGACY_KEY_MONTH_SPEND)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LedgeKitWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                for (id in ids) {
                    updateWidget(context, manager, id)
                }
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val todayPaise = if (prefs.contains(KEY_TODAY_SPEND_PAISE)) {
                prefs.getLong(KEY_TODAY_SPEND_PAISE, 0L)
            } else {
                Money.toPaise(prefs.getFloat(LEGACY_KEY_TODAY_SPEND, 0f).toDouble())
            }
            val monthPaise = if (prefs.contains(KEY_MONTH_SPEND_PAISE)) {
                prefs.getLong(KEY_MONTH_SPEND_PAISE, 0L)
            } else {
                Money.toPaise(prefs.getFloat(LEGACY_KEY_MONTH_SPEND, 0f).toDouble())
            }
            val symbol = prefs.getString(KEY_CURRENCY_SYMBOL, "₹").orEmpty().ifBlank { "₹" }
            val dueBills = prefs.getInt(KEY_DUE_BILLS_COUNT, 0)

            val views = RemoteViews(context.packageName, R.layout.widget_ledgekit_quick_add)
            views.setTextViewText(R.id.widget_today_value, formatCompactAmount(todayPaise, symbol))
            views.setTextViewText(R.id.widget_month_value, formatCompactAmount(monthPaise, symbol))
            views.setTextViewText(
                R.id.widget_bills_btn,
                if (dueBills > 0) "Bills ($dueBills)" else "Bills"
            )

            views.setOnClickPendingIntent(
                R.id.widget_add_expense_btn,
                createActionIntent(context, ACTION_ADD_EXPENSE, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_scan_odo_btn,
                createActionIntent(context, ACTION_SCAN_ODOMETER, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_bills_btn,
                createActionIntent(context, ACTION_OPEN_BILLS, 103)
            )
            views.setOnClickPendingIntent(
                R.id.widget_splits_btn,
                createActionIntent(context, ACTION_OPEN_SPLITS, 104)
            )
            views.setOnClickPendingIntent(
                R.id.widget_header_row,
                createActionIntent(context, "", 105)
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun createActionIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (action.isNotBlank()) {
                    putExtra(EXTRA_WIDGET_ACTION, action)
                }
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        internal fun formatCompactAmount(paise: Long, currencySymbol: String = "₹"): String {
            val amount = paise.coerceAtLeast(0L) / 100.0
            val sym = currencySymbol.trim().ifBlank { "₹" }
            val isInr = sym == "₹" || sym.equals("INR", ignoreCase = true)
            return when {
                isInr && amount >= 100_000.0 -> String.format(Locale.US, "%s%.1fL", sym, amount / 100_000.0)
                !isInr && amount >= 1_000_000.0 -> String.format(Locale.US, "%s%.1fM", sym, amount / 1_000_000.0)
                amount >= 10_000.0 -> String.format(Locale.US, "%s%.1fk", sym, amount / 1_000.0)
                else -> Money.formatPaise(paise.coerceAtLeast(0L), sym)
            }
        }
    }
}
