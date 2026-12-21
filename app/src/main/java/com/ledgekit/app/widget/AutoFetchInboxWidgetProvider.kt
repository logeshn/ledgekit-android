package com.ledgekit.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import com.ledgekit.app.MainActivity
import com.ledgekit.app.R
import com.ledgekit.app.data.UpiNotificationCaptureStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AutoFetchInboxWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val appCtx = context.applicationContext
        when (intent.action) {
            ACTION_ROW_CLICK -> handleRowAction(appCtx, intent)
            ACTION_ADD_ALL -> handleAddAll(appCtx)
            ACTION_REFRESH -> refreshAll(appCtx)
        }
    }

    private fun handleRowAction(context: Context, intent: Intent) {
        val itemId = intent.getStringExtra(EXTRA_ITEM_ID).orEmpty()
        val rowAction = intent.getStringExtra(EXTRA_ROW_ACTION).orEmpty()
        if (itemId.isBlank()) return

        when (rowAction) {
            ROW_ACTION_DISMISS -> {
                UpiNotificationCaptureStore.removeByIds(context, setOf(itemId))
                refreshAll(context)
                showToast(context, "Dismissed captured alert")
            }

            ROW_ACTION_EDIT -> {
                val editIntent = Intent(context, AutoFetchQuickEditActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_ITEM_ID, itemId)
                }
                context.startActivity(editIntent)
            }

            ROW_ACTION_ADD -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val item = UpiNotificationCaptureStore.queueFlow(context).value
                            .firstOrNull { it.id == itemId }
                        if (item != null) {
                            val res = AutoFetchWidgetCommitHelper.commitPendingItems(context, listOf(item))
                            if (res.committedCount > 0) {
                                val amt = AutoFetchWidgetCommitHelper.formatAmount(res.lastAmountPaise, res.currencySymbol)
                                showToast(context, "Added ${res.lastTitle} ($amt)")
                            }
                        } else {
                            refreshAll(context)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    private fun handleAddAll(context: Context) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val items = UpiNotificationCaptureStore.queueFlow(context).value
                if (items.isNotEmpty()) {
                    val res = AutoFetchWidgetCommitHelper.commitPendingItems(context, items)
                    if (res.committedCount > 0) {
                        showToast(context, "Added ${res.committedCount} auto-fetched transactions")
                    }
                } else {
                    refreshAll(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_ROW_CLICK = "com.ledgekit.app.widget.ACTION_AUTOFETCH_ROW_CLICK"
        const val ACTION_ADD_ALL = "com.ledgekit.app.widget.ACTION_AUTOFETCH_ADD_ALL"
        const val ACTION_REFRESH = "com.ledgekit.app.widget.ACTION_AUTOFETCH_REFRESH"

        const val EXTRA_ITEM_ID = "extra_autofetch_item_id"
        const val EXTRA_ROW_ACTION = "extra_autofetch_row_action"

        const val ROW_ACTION_ADD = "add"
        const val ROW_ACTION_EDIT = "edit"
        const val ROW_ACTION_DISMISS = "dismiss"

        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx) ?: return
            val ids = manager.getAppWidgetIds(
                ComponentName(appCtx, AutoFetchInboxWidgetProvider::class.java)
            )
            if (ids.isEmpty()) return
            for (id in ids) {
                updateWidget(appCtx, manager, id)
            }
            @Suppress("DEPRECATION")
            manager.notifyAppWidgetViewDataChanged(ids, R.id.autofetch_list)
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val pendingCount = UpiNotificationCaptureStore.queueFlow(context).value.size
            val views = RemoteViews(context.packageName, R.layout.widget_autofetch_inbox)

            views.setTextViewText(R.id.autofetch_title, "Auto-Fetch Inbox ($pendingCount)")
            views.setViewVisibility(
                R.id.autofetch_add_all_btn,
                if (pendingCount > 0) View.VISIBLE else View.GONE
            )

            // RemoteViewsService for scrollable live pending rows
            val serviceIntent = Intent(context, AutoFetchInboxWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            @Suppress("DEPRECATION")
            views.setRemoteAdapter(R.id.autofetch_list, serviceIntent)
            views.setEmptyView(R.id.autofetch_list, R.id.autofetch_empty_view)

            // PendingIntentTemplate for per-row Add / Edit / Dismiss fill-in intents
            val rowTemplateIntent = Intent(context, AutoFetchInboxWidgetProvider::class.java).apply {
                action = ACTION_ROW_CLICK
            }
            val rowPendingIntent = PendingIntent.getBroadcast(
                context,
                300 + appWidgetId,
                rowTemplateIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            views.setPendingIntentTemplate(R.id.autofetch_list, rowPendingIntent)

            // Add All button
            val addAllIntent = Intent(context, AutoFetchInboxWidgetProvider::class.java).apply {
                action = ACTION_ADD_ALL
            }
            views.setOnClickPendingIntent(
                R.id.autofetch_add_all_btn,
                PendingIntent.getBroadcast(
                    context,
                    401,
                    addAllIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            // Refresh button
            val refreshIntent = Intent(context, AutoFetchInboxWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            views.setOnClickPendingIntent(
                R.id.autofetch_refresh_btn,
                PendingIntent.getBroadcast(
                    context,
                    402,
                    refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            // Empty view opens app
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            views.setOnClickPendingIntent(
                R.id.autofetch_empty_view,
                PendingIntent.getActivity(
                    context,
                    403,
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
