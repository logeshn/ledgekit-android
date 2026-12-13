package com.ledgekit.app.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ledgekit.app.data.UpiNotificationParser
import com.ledgekit.app.data.UpiPendingCaptureStore

/**
 * 100% opt-in, on-device NotificationListenerService that watches allowlisted Indian UPI
 * and bank/SMS alert notifications when the user explicitly enables Auto-Capture in Settings.
 * Zero data leaves the device.
 */
class UpiNotificationCaptureService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val statusBarNotif = sbn ?: return
        val pkg = statusBarNotif.packageName ?: return
        if (pkg == packageName) return
        if (!UpiPendingCaptureStore.isEnabled(applicationContext)) return

        val sourceLabel = ALLOWED_PACKAGES[pkg] ?: return
        val extras = statusBarNotif.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val body = if (bigText.length >= text.length) bigText else text
        if (title.isBlank() && body.isBlank()) return

        val parsed = UpiNotificationParser.parse(title = title, body = body, sourceApp = sourceLabel) ?: return
        UpiPendingCaptureStore.enqueue(applicationContext, parsed)
    }

    companion object {
        private val ALLOWED_PACKAGES: Map<String, String> = mapOf(
            "com.google.android.apps.nbu.paisa.user" to "GPay",
            "com.phonepe.app" to "PhonePe",
            "net.one97.paytm" to "Paytm",
            "in.org.npci.upiapp" to "BHIM",
            "com.dreamplug.androidapp" to "CRED",
            "in.amazon.mShop.android.shopping" to "Amazon Pay",
            "com.whatsapp" to "WhatsApp Pay",
            "com.google.android.apps.messaging" to "SMS",
            "com.samsung.android.messaging" to "SMS",
            "com.android.mms" to "SMS",
            "com.oneplus.mms" to "SMS",
            "com.snapwork.hdfc" to "HDFC",
            "com.csam.icici.bank.imobile" to "ICICI",
            "com.sbi.lotusintouch" to "SBI",
            "com.axis.mobile" to "Axis",
            "com.msf.kbank.mobile" to "Kotak",
            "com.idfcfirstbank.optimus" to "IDFC"
        )

        fun isNotificationAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                .orEmpty()
            val expected = ComponentName(context, UpiNotificationCaptureService::class.java).flattenToString()
            return flat.split(':').any { entry ->
                entry.equals(expected, ignoreCase = true) ||
                    entry.contains(UpiNotificationCaptureService::class.java.simpleName)
            }
        }

        fun openNotificationAccessSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
