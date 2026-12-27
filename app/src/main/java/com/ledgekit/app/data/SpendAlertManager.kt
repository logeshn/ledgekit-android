package com.ledgekit.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ledgekit.app.ui.components.formatINR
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
        wallets: List<WalletEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        selectedWalletId: Long? = null
    ): Double = Money.fromPaise(
        LedgerQueries.budgetSpentPaise(
            budget = budget,
            transactions = transactions,
            categories = categories,
            wallets = wallets,
            selectedWalletId = selectedWalletId,
            nowMillis = nowMillis
        )
    )

    fun evaluateAlerts(
        transactions: List<TransactionEntity>,
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>,
        wallets: List<WalletEntity> = emptyList(),
        nowMillis: Long = System.currentTimeMillis(),
        rolloverEnabled: Boolean = false
    ): List<SpendAlertItem> {
        val alerts = mutableListOf<SpendAlertItem>()
        val now = nowMillis
        val catMap = categories.associateBy { it.id }
        val walletMap = wallets.associateBy { it.id }
        val primarySymbol = LedgerQueries.primaryCurrencySymbol(wallets)

        val scoped = LedgerQueries.scopeTransactions(transactions, wallets, selectedWalletId = null, includeIncomingTransfers = false)
        val paidExpenses = scoped.filter { LedgerQueries.isCounted(it, now) && it.type == TxType.EXPENSE }

        // 1. Budget threshold alerts (80% warning & 100% exceeded) using shared LedgerQueries / BudgetRolloverEngine
        for (budget in budgets) {
            if (budget.effectiveLimitAmountPaise <= 0L) continue
            val budgetSymbol = budget.walletId?.let { walletMap[it]?.currencySymbol?.ifBlank { null } }
                ?: primarySymbol
            val (spentPaise, effectiveLimitPaise) = if (rolloverEnabled && budget.periodDays == 30) {
                val status = BudgetRolloverEngine.compute(
                    budget = budget,
                    categories = categories,
                    transactions = transactions,
                    rolloverEnabled = true,
                    wallets = wallets,
                    selectedWalletId = null,
                    nowMillis = now
                )
                status.currentMonthSpentPaise to status.effectiveLimitPaise
            } else {
                LedgerQueries.budgetSpentPaise(
                    budget = budget,
                    transactions = transactions,
                    categories = categories,
                    wallets = wallets,
                    selectedWalletId = null,
                    nowMillis = now
                ) to budget.effectiveLimitAmountPaise
            }
            if (effectiveLimitPaise <= 0L) continue
            val spent = Money.fromPaise(spentPaise)
            val effectiveLimit = Money.fromPaise(effectiveLimitPaise)
            val pct = ((spentPaise.toDouble() / effectiveLimitPaise.toDouble()) * 100.0).roundToInt()
            val periodLabel = if (budget.periodDays == 30) "this month" else "in the last ${budget.periodDays}d"
            if (pct >= 100) {
                alerts.add(
                    SpendAlertItem(
                        id = "budget_over_${budget.id}",
                        title = "${budget.name} budget exceeded ($pct%)",
                        message = "Spent ${formatINR(spent, budgetSymbol)} of ${formatINR(effectiveLimit, budgetSymbol)} $periodLabel.",
                        severity = SpendAlertSeverity.CRITICAL
                    )
                )
            } else if (pct >= 80) {
                alerts.add(
                    SpendAlertItem(
                        id = "budget_near_${budget.id}",
                        title = "${budget.name} at $pct% of limit",
                        message = "${formatINR((effectiveLimit - spent).coerceAtLeast(0.0), budgetSymbol)} left before hitting ${formatINR(effectiveLimit, budgetSymbol)} $periodLabel.",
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
        val thisWeekRange = TimeRange(last7Cutoff, LedgerQueries.endOfDayExclusiveMillis(now))
        val prev4WeeksRange = TimeRange(prev4WeeksStart, last7Cutoff)
        val thisWeekDelivery = Money.fromPaise(LedgerQueries.expensePaise(deliveryTxs, thisWeekRange, now))
        val prev4WeeksTotal = Money.fromPaise(LedgerQueries.expensePaise(deliveryTxs, prev4WeeksRange, now))
        val prev4WeekAvg = prev4WeeksTotal / 4.0
        if (thisWeekDelivery >= 500.0 && prev4WeekAvg >= 200.0) {
            val spikePct = (((thisWeekDelivery - prev4WeekAvg) / prev4WeekAvg) * 100.0).roundToInt()
            if (spikePct >= 25) {
                alerts.add(
                    SpendAlertItem(
                        id = "delivery_spike_week",
                        title = "Food & delivery spend up $spikePct% this week",
                        message = "${formatINR(thisWeekDelivery, primarySymbol)} in the last 7 days vs ${formatINR(prev4WeekAvg, primarySymbol)}/wk 4-week average.",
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

        val todayKey = DateTimeFormatters.formatIsoDate(System.currentTimeMillis())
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

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            4102,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledgekit)
            .setColor(0xFF2563EB.toInt())
            .setContentTitle(primary.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        return runCatching {
            NotificationManagerCompat.from(context).notify(4102, notification)
            prefs(context).edit().putString(KEY_LAST_ALERT_DAY, todayKey).apply()
            true
        }.getOrDefault(false)
    }
}
