package com.ledgekit.app.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.ledgekit.app.data.UpiNotificationCaptureStore

/**
 * On-device NotificationListenerService that captures payment alerts from known
 * Indian UPI & bank apps into [UpiNotificationCaptureStore] for user review.
 *
 * Strictly privacy-first:
 * - Only inspects packages in [UpiNotificationCaptureStore.SUPPORTED_PACKAGES].
 * - Skips promotional, ongoing, and group-summary notifications.
 * - NEVER auto-inserts into Room; items wait in the review queue until approved.
 */
class UpiNotificationListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg !in UpiNotificationCaptureStore.SUPPORTED_PACKAGES) return
        if (!UpiNotificationCaptureStore.isCaptureEnabled(applicationContext)) return
        if (isNonTransactionalNotification(notification)) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = bigText.ifBlank {
            extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        }
        if (title.isBlank() && text.isBlank()) return

        val parsed = UpiNotificationCaptureStore.parseNotificationPayload(
            packageName = pkg,
            title = title,
            body = text,
            timestampMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        ) ?: return

        UpiNotificationCaptureStore.enqueue(applicationContext, parsed)
    }

    private fun isNonTransactionalNotification(notification: Notification): Boolean {
        val isOngoingOrSummary = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isPromoCategory = notification.category == Notification.CATEGORY_PROMO ||
            notification.category == Notification.CATEGORY_RECOMMENDATION ||
            notification.category == Notification.CATEGORY_SOCIAL
        return isOngoingOrSummary || isPromoCategory
    }

    companion object {
        fun isNotificationAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, UpiNotificationListenerService::class.java).flattenToString()
            return flat.split(':').any {
                it.equals(target, ignoreCase = true) ||
                    it.contains(UpiNotificationListenerService::class.java.simpleName)
            }
        }
    }
}
