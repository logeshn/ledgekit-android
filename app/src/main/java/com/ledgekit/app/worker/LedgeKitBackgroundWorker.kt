package com.ledgekit.app.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ledgekit.app.data.AppDatabase
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.RecurringBillsStore
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.data.TxType
import com.ledgekit.app.widget.LedgeKitWidgetProvider
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.Calendar
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Persistent periodic background worker (WorkManager) that runs even when LedgeKit is closed:
 * 1. Refreshes the Home Screen Quick-Add Widget snapshot.
 * 2. Evaluates due recurring bills + unified budget/delivery spend alerts and posts daily notifications.
 * 3. Runs silent Google Drive Auto-Backup when due (Daily / Weekly) and signed in.
 */
class LedgeKitBackgroundWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        return try {
            val db = AppDatabase.getInstance(context)
            val dao = db.dao()

            val transactions = dao.getTransactionsOnce()
            val budgets = dao.getBudgetsOnce()
            val categories = dao.getCategoriesOnce()
            val wallets = dao.getWalletsOnce()
            val bills = RecurringBillsStore.loadBillsSuspend(context)

            // 1. Refresh Home Screen Widget Snapshot
            val dueBillsCount = bills.count {
                it.isActive && RecurringBillsStore.daysUntilDue(it) <= it.remindDaysBefore
            }
            val calNow = Calendar.getInstance()
            val curYear = calNow.get(Calendar.YEAR)
            val curMonth = calNow.get(Calendar.MONTH)
            val curDay = calNow.get(Calendar.DAY_OF_YEAR)
            var todaySpend = 0.0
            var monthSpend = 0.0
            for (tx in transactions) {
                if (tx.isPaid && tx.type == TxType.EXPENSE) {
                    val c = Calendar.getInstance().apply { timeInMillis = tx.dateMillis }
                    if (c.get(Calendar.YEAR) == curYear && c.get(Calendar.MONTH) == curMonth) {
                        monthSpend += tx.amount
                        if (c.get(Calendar.DAY_OF_YEAR) == curDay) {
                            todaySpend += tx.amount
                        }
                    }
                }
            }
            LedgeKitWidgetProvider.updateSnapshotAndRefresh(
                context = context,
                todaySpend = todaySpend,
                monthSpend = monthSpend,
                dueBillsCount = dueBillsCount,
                currencySymbol = wallets.firstOrNull()?.currencySymbol ?: "₹"
            )

            // 2. Evaluate Daily Smart Spend & Due Bill Alerts
            if (SpendAlertManager.isAlertsEnabled(context)) {
                val spendAlerts = if (transactions.isNotEmpty()) {
                    SpendAlertManager.evaluateAlerts(transactions, budgets, categories, wallets)
                } else emptyList()
                val billAlerts = RecurringBillsStore.evaluateDueBillAlerts(bills)
                val combined = billAlerts + spendAlerts
                if (combined.isNotEmpty()) {
                    SpendAlertManager.maybePostDailyNotification(context, combined, force = false)
                }
            }

            // 3. Silent Scheduled Google Drive Auto-Backup (Daily / Weekly)
            if (SpendAlertManager.isAutoBackupDue(context)) {
                runCatching {
                    val token = fetchSilentDriveToken(context)
                    if (!token.isNullOrBlank()) {
                        val plainJson = BackupAndCsvManager.exportFullBackupJson(dao, context, db)
                        val payload = GoogleDriveAuthManager.prepareUploadPayload(context, plainJson)
                        GoogleDriveAuthManager.uploadBackupToDrive(token, payload)
                        GoogleDriveAuthManager.saveLastSyncTime(context, System.currentTimeMillis())
                    }
                }
            }

            SpendAlertManager.recordBackgroundRun(context)
            Result.success()
        } catch (_: Throwable) {
            Result.retry()
        }
    }

    private suspend fun fetchSilentDriveToken(context: Context): String? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                val req = GoogleDriveAuthManager.buildAuthorizationRequest()
                GoogleDriveAuthManager.getAuthorizationClient(context)
                    .authorize(req)
                    .addOnSuccessListener { authResult ->
                        val token = if (!authResult.hasResolution()) authResult.accessToken else null
                        if (cont.isActive) cont.resume(token)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    companion object {
        private const val UNIQUE_WORK_NAME = "ledgekit_periodic_alerts_and_backup_v1"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build()
            val request = PeriodicWorkRequestBuilder<LedgeKitBackgroundWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
