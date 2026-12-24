package com.ledgekit.app.widget

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.ledgekit.app.R
import com.ledgekit.app.data.PendingCapturedNotification
import com.ledgekit.app.data.TxType
import com.ledgekit.app.data.UpiNotificationCaptureStore

class AutoFetchInboxWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory {
        return AutoFetchInboxRemoteViewsFactory(applicationContext)
    }
}

private class AutoFetchInboxRemoteViewsFactory(
    private val context: Context
) : RemoteViewsService.RemoteViewsFactory {

    private var items: List<PendingCapturedNotification> = emptyList()

    override fun onCreate() {
        items = UpiNotificationCaptureStore.queueFlow(context).value
    }

    override fun onDataSetChanged() {
        items = UpiNotificationCaptureStore.queueFlow(context).value
    }

    override fun onDestroy() {
        items = emptyList()
    }

    override fun getCount(): Int = items.size

    override fun getViewAt(position: Int): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_autofetch_inbox_row)
        val item = items.getOrNull(position) ?: return views

        val sourceShort = AutoFetchWidgetCommitHelper.shortSourceLabel(item.appLabel)
        val relTime = AutoFetchWidgetCommitHelper.formatRelativeTime(item.timestampMillis)
        val formattedAmount = AutoFetchWidgetCommitHelper.formatAmount(item.amountPaise, "₹")

        val amountColorRes = when (item.txType) {
            TxType.INCOME -> R.color.widget_amount_income
            TxType.TRANSFER -> R.color.widget_amount_transfer
            else -> R.color.widget_text_primary
        }
        val amountColor = ContextCompat.getColor(context, amountColorRes)
        val prefix = if (item.txType == TxType.INCOME) "+" else ""

        val metaText = buildString {
            append("· ")
            append(relTime)
            if (item.accountHint.isNotBlank()) {
                append(" · ")
                append(item.accountHint.take(18))
            }
        }

        views.setTextViewText(R.id.row_merchant, item.merchant)
        views.setTextViewText(R.id.row_source, sourceShort)
        views.setTextViewText(R.id.row_amount, "$prefix$formattedAmount")
        views.setTextColor(R.id.row_amount, amountColor)
        views.setTextViewText(R.id.row_meta, metaText)

        views.setOnClickFillInIntent(
            R.id.row_btn_edit,
            Intent().apply {
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ITEM_ID, item.id)
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ROW_ACTION, AutoFetchInboxWidgetProvider.ROW_ACTION_EDIT)
            }
        )
        views.setOnClickFillInIntent(
            R.id.row_btn_add,
            Intent().apply {
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ITEM_ID, item.id)
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ROW_ACTION, AutoFetchInboxWidgetProvider.ROW_ACTION_ADD)
            }
        )
        views.setOnClickFillInIntent(
            R.id.row_btn_dismiss,
            Intent().apply {
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ITEM_ID, item.id)
                putExtra(AutoFetchInboxWidgetProvider.EXTRA_ROW_ACTION, AutoFetchInboxWidgetProvider.ROW_ACTION_DISMISS)
            }
        )

        return views
    }

    override fun getLoadingView(): RemoteViews? = null

    override fun getViewTypeCount(): Int = 1

    override fun getItemId(position: Int): Long = items.getOrNull(position)?.id?.hashCode()?.toLong() ?: position.toLong()

    override fun hasStableIds(): Boolean = true
}
