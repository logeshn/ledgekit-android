package com.ledgekit.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ledgekit.app.ui.components.formatINR
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class AutoBackupFrequency(val label: String, val intervalMillis: Long) {
    OFF("Off", Long.MAX_VALUE),
    DAILY("Daily", 24L * 60L * 60L * 1000L),
    WEEKLY("Weekly", 7L * 24L * 60L * 60L * 1000L)
}

enum class SpendAlertSeverity {
    CRITICAL,
    WARNING,
    INFO
}

data class SpendAlertItem(
    val id: String,
    val title: String,
    val message: String,
    val severity: SpendAlertSeverity
)

object SpendAlertManager {
    private const val PREFS_NAME = "ledgekit_automation_prefs"
    private const val KEY_ALERTS_ENABLED = "spend_alerts_enabled"
    private const val KEY_LAST_ALERT_DAY = "spend_alerts_last_day"
    private const val KEY_AUTO_BACKUP_FREQ = "auto_drive_backup_freq"
    private const val KEY_LAST_BG_RUN = "last_background_worker_run_millis"
    private const val KEY_SCREEN_PRIVACY = "screen_privacy_flag_secure"
    private const val CHANNEL_ID = "ledgekit_spend_alerts"

    private val DELIVERY_KEYWORDS = listOf(
        "swiggy", "zomato", "instamart", "zepto", "blinkit",
        "online order", "food", "dining", "dinner", "lunch", "breakfast", "snacks"
    )

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAlertsEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ALERTS_ENABLED, true)

    fun setAlertsEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ALERTS_ENABLED, enabled).apply()
    }

    fun getAutoBackupFrequency(context: Context): AutoBackupFrequency {
        val raw = prefs(context).getString(KEY_AUTO_BACKUP_FREQ, AutoBackupFrequency.OFF.name)
        return AutoBackupFrequency.entries.firstOrNull { it.name == raw } ?: AutoBackupFrequency.OFF
    }

    fun setAutoBackupFrequency(context: Context, freq: AutoBackupFrequency) {
        prefs(context).edit().putString(KEY_AUTO_BACKUP_FREQ, freq.name).apply()
    }

    fun recordBackgroundRun(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_BG_RUN, nowMillis).apply()
    }

    fun getLastBackgroundRunMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_BG_RUN, 0L)

    fun isScreenPrivacyEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SCREEN_PRIVACY, false)

    fun setScreenPrivacyEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SCREEN_PRIVACY, enabled).apply()
    }

    fun isAutoBackupDue(context: Context): Boolean {
        val freq = getAutoBackupFrequency(context)
        if (freq == AutoBackupFrequency.OFF) return false
        val email = GoogleDriveAuthManager.getSavedEmail(context)
        if (email.isNullOrBlank() || email == "offline@local") return false
        val lastSync = GoogleDriveAuthManager.getLastSyncTime(context)
        return (System.currentTimeMillis() - lastSync) >= freq.intervalMillis
    }

    /**
     * Single source of truth for budget spent calculation, shared by both
     * FinanceUiState (Budgets screen) and SpendAlertManager (notifications).
     * Honors wallet scope, monthly/custom period boundaries, and full multi-level descendant categories.
     */
    fun calculateBudgetSpent(
        budget: BudgetEntity,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Double {
        val childIds = if (budget.categoryId != null) {
            val result = mutableSetOf(budget.categoryId)
            val queue = ArrayDeque<Long>()
            queue.add(budget.categoryId)
            while (queue.isNotEmpty()) {
                val curr = queue.removeFirst()
                for (cat in categories) {
                    if (cat.parentCategoryId == curr && result.add(cat.id)) {
                        queue.add(cat.id)
                    }
                }
            }
            result
        } else emptySet()

        val windowStart = if (budget.periodDays == 30) {
            Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } else {
            nowMillis - budget.periodDays.coerceAtLeast(1).toLong() * 86_400_000L
        }

        val endOfToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val effectiveWalletId = budget.walletId
        val scopedTxs = when {
            effectiveWalletId != null -> transactions.filter { it.walletId == effectiveWalletId }
            wallets.isNotEmpty() -> {
                val primarySymbol = wallets.firstOrNull()?.currencySymbol ?: "₹"
                val walletIds = wallets.filter { it.currencySymbol == primarySymbol }.map { it.id }.toSet()
                transactions.filter { it.walletId in walletIds }
            }
            else -> transactions
        }

        return scopedTxs
            .filter { tx ->
                val isUpcoming = !tx.isPaid || tx.dateMillis > endOfToday
                !isUpcoming &&
                    tx.type == TxType.EXPENSE &&
                    tx.dateMillis in windowStart..nowMillis &&
                    (budget.categoryId == null || tx.categoryId in childIds)
            }
            .let { list -> Money.sumExact(list.map { it.amount }) }
    }

    fun evaluateAlerts(
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<SpendAlertItem> {
        val alerts = mutableListOf<SpendAlertItem>()
        val now = nowMillis
        val catMap = categories.associateBy { it.id }

        val paidExpenses = transactions.filter { it.isPaid && it.type == TxType.EXPENSE }

        // 1. Budget threshold alerts (80% warning & 100% exceeded) using shared calculateBudgetSpent
        for (budget in budgets) {
            if (budget.limitAmount <= 0.0) continue
            val spent = calculateBudgetSpent(budget, transactions, categories, wallets, now)
            val pct = ((spent / budget.limitAmount) * 100.0).roundToInt()
            val periodLabel = if (budget.periodDays == 30) "this month" else "in the last ${budget.periodDays}d"
            if (pct >= 100) {
                alerts.add(
                    SpendAlertItem(
                        id = "budget_over_${budget.id}",
                        title = "${budget.name} budget exceeded ($pct%)",
                        message = "Spent ${formatINR(spent)} of ${formatINR(budget.limitAmount)} $periodLabel.",
                        severity = SpendAlertSeverity.CRITICAL
                    )
                )
            } else if (pct >= 80) {
                alerts.add(
                    SpendAlertItem(
                        id = "budget_near_${budget.id}",
                        title = "${budget.name} at $pct% of limit",
                        message = "${formatINR(budget.limitAmount - spent)} left before hitting ${formatINR(budget.limitAmount)} $periodLabel.",
                        severity = SpendAlertSeverity.WARNING
                    )
                )
            }
        }

        // 2. Weekly food/delivery spike vs 4-week rolling average
        val weekMs = 7L * 24L * 60L * 60L * 1000L
        val last7Cutoff = now - weekMs
        val prev4WeeksStart = now - 5L * weekMs
        val deliveryTxs = paidExpenses.filter { tx ->
            val catName = catMap[tx.categoryId]?.name.orEmpty().lowercase(Locale.US)
            val parentName = catMap[tx.categoryId]?.parentCategoryId?.let { catMap[it]?.name }.orEmpty().lowercase(Locale.US)
            val blob = "${tx.title} ${tx.note} $catName $parentName".lowercase(Locale.US)
            DELIVERY_KEYWORDS.any { blob.contains(it) }
        }
        val thisWeekDelivery = deliveryTxs.filter { it.dateMillis in last7Cutoff..now }.sumOf { it.amount }
        val prev4WeeksTotal = deliveryTxs.filter { it.dateMillis in prev4WeeksStart until last7Cutoff }.sumOf { it.amount }
        val prev4WeekAvg = prev4WeeksTotal / 4.0
        if (thisWeekDelivery >= 500.0 && prev4WeekAvg >= 200.0) {
            val spikePct = (((thisWeekDelivery - prev4WeekAvg) / prev4WeekAvg) * 100.0).roundToInt()
            if (spikePct >= 25) {
                alerts.add(
                    SpendAlertItem(
                        id = "delivery_spike_week",
                        title = "Food & delivery spend up $spikePct% this week",
                        message = "${formatINR(thisWeekDelivery)} in the last 7 days vs ${formatINR(prev4WeekAvg)}/wk 4-week average.",
                        severity = SpendAlertSeverity.WARNING
                    )
                )
            }
        }

        return alerts
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun maybePostDailyNotification(context: Context, alerts: List<SpendAlertItem>, force: Boolean = false): Boolean {
        if (alerts.isEmpty()) return false
        if (!force && !isAlertsEnabled(context)) return false
        if (!hasNotificationPermission(context)) return false

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        if (!force && prefs(context).getString(KEY_LAST_ALERT_DAY, null) == todayKey) {
            return false
        }

        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Budget & Spend Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts when monthly budgets cross 80%/100% or weekly delivery spend spikes."
            }
            mgr.createNotificationChannel(channel)
        }

        val primary = alerts.first()
        val extraCount = alerts.size - 1
        val body = if (extraCount > 0) {
            "${primary.message} (+$extraCount more alert${if (extraCount == 1) "" else "s"})"
        } else {
            primary.message
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(primary.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(4102, notification)
            prefs(context).edit().putString(KEY_LAST_ALERT_DAY, todayKey).apply()
            true
        }.getOrDefault(false)
        return true
    }
}
