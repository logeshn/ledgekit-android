package com.ledgekit.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

/**
 * Schedules and posts normal, swipe-to-dismiss local Android notifications
 * for LedgeKit's daily reminders (2027 Blind Vault, Daily Expenses, Fuel Log, Bills & Debts).
 * Never uses sticky/ongoing flags and works 100% offline.
 */
object DailyReminderNotificationManager {
    const val CHANNEL_ID = "ledgekit_daily_reminders_v1"
    const val EXTRA_REMINDER_SERVICE = "extra_daily_reminder_service"
    const val EXTRA_REMINDER_ROUTE = "extra_daily_reminder_route"

    private const val ACTION_FIRE_REMINDER = "com.ledgekit.app.ACTION_DAILY_REMINDER"
    private const val URGENT_HOUR = 22
    private const val URGENT_MINUTE = 30

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "LedgeKit Daily Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Normal swipe-to-dismiss reminders for 2027 Vault, Daily Expenses, Fuel Log & Bills"
        }
        nm.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED

    fun rescheduleAll(context: Context) {
        val appCtx = context.applicationContext
        val s = Hub2027Store.loadReminderSettings(appCtx)
        ensureChannel(appCtx)

        if (s.vaultEnabled) {
            scheduleDailyAlarm(appCtx, DailyReminderService.VAULT_DAILY, s.vaultHour, s.vaultMinute)
        } else {
            cancelAlarm(appCtx, DailyReminderService.VAULT_DAILY)
        }

        if (s.vaultEnabled && s.vaultUrgentEnabled) {
            scheduleDailyAlarm(appCtx, DailyReminderService.VAULT_URGENT, URGENT_HOUR, URGENT_MINUTE)
        } else {
            cancelAlarm(appCtx, DailyReminderService.VAULT_URGENT)
        }

        if (s.expenseEnabled) {
            scheduleDailyAlarm(appCtx, DailyReminderService.DAILY_EXPENSE, s.expenseHour, s.expenseMinute)
        } else {
            cancelAlarm(appCtx, DailyReminderService.DAILY_EXPENSE)
        }

        if (s.fuelEnabled) {
            scheduleWeeklyAlarm(
                appCtx,
                DailyReminderService.FUEL_LOG,
                s.fuelDayOfWeek,
                s.fuelHour,
                s.fuelMinute
            )
        } else {
            cancelAlarm(appCtx, DailyReminderService.FUEL_LOG)
        }

        if (s.billsEnabled) {
            scheduleDailyAlarm(appCtx, DailyReminderService.BILLS_DEBTS, s.billsHour, s.billsMinute)
        } else {
            cancelAlarm(appCtx, DailyReminderService.BILLS_DEBTS)
        }
    }

    private fun scheduleDailyAlarm(
        context: Context,
        service: DailyReminderService,
        hour: Int,
        minute: Int
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        val pi = buildAlarmPendingIntent(context, service)
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }

    private fun scheduleWeeklyAlarm(
        context: Context,
        service: DailyReminderService,
        dayOfWeek: Int,
        hour: Int,
        minute: Int
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val cal = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.WEEK_OF_YEAR, 1)
            }
        }
        val pi = buildAlarmPendingIntent(context, service)
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            cal.timeInMillis,
            AlarmManager.INTERVAL_DAY * 7L,
            pi
        )
    }

    private fun cancelAlarm(context: Context, service: DailyReminderService) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(buildAlarmPendingIntent(context, service))
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        service: DailyReminderService
    ): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = ACTION_FIRE_REMINDER
            putExtra(EXTRA_REMINDER_SERVICE, service.id)
        }
        return PendingIntent.getBroadcast(
            context,
            service.notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @SuppressLint("MissingPermission")
    fun postNotification(
        context: Context,
        service: DailyReminderService,
        isTest: Boolean = false
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val deposits = Hub2027Store.loadDeposits(context)
        val streak = Hub2027Store.computeCurrentStreak(deposits)
        val upiId = Hub2027Store.getTargetUpiId(context).ifBlank { "your target UPI ID" }

        val (title, body, priority) = when (service) {
            DailyReminderService.VAULT_DAILY -> Triple(
                "2027 Vault · Deposit pending (${streak}d streak)",
                "Send a fresh unique ₹ amount to $upiId. Total stays hidden.",
                NotificationCompat.PRIORITY_DEFAULT
            )
            DailyReminderService.VAULT_URGENT -> Triple(
                "90m left · 2027 Vault deposit pending!",
                "Keep your ${streak}d streak alive. Tap to transfer a unique ₹ amount.",
                NotificationCompat.PRIORITY_HIGH
            )
            DailyReminderService.DAILY_EXPENSE -> Triple(
                "Log today's expenses",
                "Quick check-in: add today's cash or manual spends to LedgeKit.",
                NotificationCompat.PRIORITY_DEFAULT
            )
            DailyReminderService.FUEL_LOG -> Triple(
                "Fuel & odometer check-in",
                "Refueled recently? Add bunk & odometer reading in Fuel Log.",
                NotificationCompat.PRIORITY_DEFAULT
            )
            DailyReminderService.BILLS_DEBTS -> Triple(
                "Bills & Debt check-in",
                "Review upcoming recurring bills and pending debt follow-ups.",
                NotificationCompat.PRIORITY_DEFAULT
            )
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REMINDER_ROUTE, service.routeKey)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            service.notificationId + 50,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val finalTitle = if (isTest) "$title (Test)" else title
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_ledgekit)
            .setColor(0xFF2563EB.toInt())
            .setContentTitle(finalTitle)
            .setContentText(body)
            .setPriority(priority)
            .setOngoing(false)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(service.notificationId, notif)
        }.onFailure { err ->
            AppLogger.warn("Daily reminder notify failed: ${err.message}", tag = "DailyReminder")
            return false
        }
        return true
    }

    internal suspend fun shouldSkipScheduledReminder(
        context: Context,
        service: DailyReminderService
    ): Boolean {
        val settings = Hub2027Store.loadReminderSettings(context)
        return when (service) {
            DailyReminderService.VAULT_DAILY ->
                !settings.vaultEnabled || Hub2027Store.hasDepositedToday(context)
            DailyReminderService.VAULT_URGENT ->
                !settings.vaultEnabled || !settings.vaultUrgentEnabled || Hub2027Store.hasDepositedToday(context)
            DailyReminderService.DAILY_EXPENSE -> {
                if (!settings.expenseEnabled) return true
                if (!settings.expenseSkipIfLoggedToday) return false
                hasAnyTransactionLoggedToday(context)
            }
            DailyReminderService.FUEL_LOG -> !settings.fuelEnabled
            DailyReminderService.BILLS_DEBTS -> !settings.billsEnabled
        }
    }

    private suspend fun hasAnyTransactionLoggedToday(context: Context): Boolean =
        runCatching {
            val startOfTodayMs = LocalDate.now()
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
            val txs = AppDatabase.getInstance(context).dao().getTransactionsOnce()
            txs.any { it.dateMillis >= startOfTodayMs }
        }.getOrDefault(false)
}

class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val serviceId = intent?.getStringExtra(DailyReminderNotificationManager.EXTRA_REMINDER_SERVICE)
            ?: return
        val service = DailyReminderService.entries.firstOrNull { it.id == serviceId } ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (!DailyReminderNotificationManager.shouldSkipScheduledReminder(context, service)) {
                    DailyReminderNotificationManager.postNotification(context, service, isTest = false)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
