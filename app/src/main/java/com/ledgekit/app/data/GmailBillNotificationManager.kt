package com.ledgekit.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import com.ledgekit.app.ui.components.formatINR

/**
 * Posts local swipe-to-dismiss Android notifications for:
 * 1. Utility & EB Bill Triggers (Google Pay TNPDCL/TNEB, TANGEDCO, Amazon Pay) even when unadded.
 * 2. Credit Card Statement Audits (flagged hidden charges vs. clean statement confirmation).
 * 3. Due-date escalation reminders (within 3 days of due date).
 */
object GmailBillNotificationManager {
    private const val CHANNEL_BILL_WATCH = "ledgekit_bill_watch_v1"
    private const val CHANNEL_CC_AUDIT = "ledgekit_cc_audit_v1"
    private const val BASE_NOTIF_ID = 5200
    private const val THREE_DAYS_MS = 3L * 24L * 3_600_000L

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_BILL_WATCH,
                "Gmail Bill Reminders",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alerts for utility & EB bills detected in Gmail even if not added to LedgeKit."
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CC_AUDIT,
                "Credit Card Hidden-Charges Audit",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Push alerts when a credit card statement arrives or hidden fees/interest are detected."
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun notifyNewAndEscalatedBills(
        context: Context,
        bills: List<WatchedBillItem>,
        config: GmailBillMonitorConfig,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val toMarkNotified = mutableSetOf<String>()
        val toMarkEscalated = mutableSetOf<String>()

        for (bill in bills.filter { it.status == WatchedBillStatus.ACTIVE }) {
            val isNew = bill.notifiedAtMillis <= 0L
            val isDueSoon = config.dueEscalationEnabled &&
                bill.escalatedAtMillis <= 0L &&
                bill.dueDateMillis != null &&
                (bill.dueDateMillis - nowMillis) in 0L..THREE_DAYS_MS

            if (isNew) {
                postBillNotification(context, bill, isEscalation = false)
                toMarkNotified.add(bill.id)
            } else if (isDueSoon) {
                postBillNotification(context, bill, isEscalation = true)
                toMarkEscalated.add(bill.id)
            }
        }

        GmailBillMonitorStore.markBillsNotified(context, toMarkNotified, nowMillis)
        GmailBillMonitorStore.markBillsEscalated(context, toMarkEscalated, nowMillis)
    }

    @SuppressLint("MissingPermission")
    private fun postBillNotification(
        context: Context,
        bill: WatchedBillItem,
        isEscalation: Boolean
    ) {
        val channelId = if (bill.kind == WatchedBillKind.CREDIT_CARD) CHANNEL_CC_AUDIT else CHANNEL_BILL_WATCH
        val amountStr = if (bill.amountPaise > 0L) formatINR(Money.fromPaise(bill.amountPaise)) else ""
        val title = when {
            isEscalation -> "Due soon: ${bill.title}${if (amountStr.isNotBlank()) " • $amountStr" else ""}"
            bill.kind == WatchedBillKind.CREDIT_CARD && bill.hiddenCharges.isNotEmpty() -> {
                val count = bill.hiddenCharges.size
                "$count Hidden Charge${if (count > 1) "s" else ""} Found • ${bill.title}"
            }
            bill.kind == WatchedBillKind.CREDIT_CARD && bill.pdfLockedNeedsPassword -> {
                "Statement Ready (PDF Locked) • ${bill.title}"
            }
            bill.kind == WatchedBillKind.CREDIT_CARD -> {
                "Clean Card Statement • ${bill.title}${if (amountStr.isNotBlank()) " • $amountStr" else ""}"
            }
            else -> {
                "${bill.title}${if (amountStr.isNotBlank()) " • $amountStr" else ""} (${bill.dueDateLabel})"
            }
        }

        val body = when {
            bill.kind == WatchedBillKind.CREDIT_CARD && bill.hiddenCharges.isNotEmpty() -> {
                val feesSum = formatINR(Money.fromPaise(bill.hiddenCharges.sumOf { it.amountPaise }))
                val labels = bill.hiddenCharges.joinToString(", ") { it.label }
                "${bill.dueDateLabel} • Flagged $feesSum ($labels). Tap to inspect audit."
            }
            bill.kind == WatchedBillKind.CREDIT_CARD && bill.pdfLockedNeedsPassword -> {
                "${bill.dueDateLabel} • Add your local PDF password in Settings → Gmail Bill Monitor to audit hidden charges."
            }
            bill.kind == WatchedBillKind.CREDIT_CARD -> {
                "${bill.dueDateLabel} • 0 hidden fees, interest, or surcharges detected."
            }
            else -> {
                "${bill.subtitle} • Detected from ${bill.source} (not yet added to LedgeKit)."
            }
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = BASE_NOTIF_ID + (bill.id.hashCode() and 0x0FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = if (bill.hiddenCharges.isNotEmpty() || isEscalation) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(priority)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(notifId, notification)
    }

    private fun hasPermission(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
}
