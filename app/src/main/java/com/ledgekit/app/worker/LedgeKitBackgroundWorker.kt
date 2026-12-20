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
import com.ledgekit.app.data.ReceiptAttachmentStore
import com.ledgekit.app.data.AppLogger
import com.ledgekit.app.data.BackupAndCsvManager
import com.ledgekit.app.data.BackupSyncMerger
import com.ledgekit.app.data.CrashReporter
import kotlinx.coroutines.CancellationException
import com.ledgekit.app.data.FeatureFlagsStore
import com.ledgekit.app.data.GoogleDriveAuthManager
import com.ledgekit.app.data.LedgerQueries
import com.ledgekit.app.data.RecurringBillsStore
import com.ledgekit.app.data.SpendAlertManager
import com.ledgekit.app.widget.LedgeKitWidgetProvider
import kotlinx.coroutines.suspendCancellableCoroutine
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
            val snapshot = LedgerQueries.computeWidgetSnapshot(transactions, wallets)
            LedgeKitWidgetProvider.updateSnapshotAndRefresh(
                context = context,
                todaySpend = snapshot.todaySpend,
                monthSpend = snapshot.monthSpend,
                dueBillsCount = dueBillsCount,
                currencySymbol = snapshot.currencySymbol
            )

            // 2. Evaluate Daily Smart Spend & Due Bill Alerts
            if (SpendAlertManager.isAlertsEnabled(context)) {
                val spendAlerts = if (transactions.isNotEmpty()) {
                    SpendAlertManager.evaluateAlerts(
                        transactions = transactions,
                        budgets = budgets,
                        categories = categories,
                        wallets = wallets,
                        rolloverEnabled = FeatureFlagsStore.isBudgetRolloverEnabled(context)
                    )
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
                        val localJson = BackupAndCsvManager.exportFullBackupJson(dao, context, db)
                        val baseJson = BackupSyncMerger.loadBaseSnapshot(context)
                        val remoteJson = runCatching {
                            val raw = GoogleDriveAuthManager.downloadBackupFromDrive(token)
                            GoogleDriveAuthManager.unwrapDownloadedPayload(context, raw)
                        }.getOrNull()
                        val finalJson = if (!remoteJson.isNullOrBlank()) {
                            val merged = BackupSyncMerger.mergeBackupJson(baseJson, remoteJson, localJson, preferLocalOnTie = true)
                            BackupAndCsvManager.restoreFullBackupJson(db, dao, merged, context)
                            merged
                        } else {
                            localJson
                        }
                        val payload = GoogleDriveAuthManager.prepareUploadPayload(context, finalJson)
                        GoogleDriveAuthManager.uploadBackupToDrive(token, payload)
                        BackupSyncMerger.saveBaseSnapshot(context, finalJson)
                        GoogleDriveAuthManager.saveLastSyncTime(context, System.currentTimeMillis())
                    }
                }.onFailure { err ->
                    if (err is CancellationException) throw err
                    AppLogger.warn("Auto-backup failed: ${err.message}", tag = "BgWorker")
                    CrashReporter.recordNonFatal(context, "BgWorker.autoBackup", err)
                }
            }

            // 4. Garbage-collect orphaned receipt attachments whose transactions were deleted
            runCatching {
                ReceiptAttachmentStore.pruneOrphanReceipts(context, transactions.map { it.note })
            }.onFailure { err ->
                if (err is CancellationException) throw err
            }

            SpendAlertManager.recordBackgroundRun(context)
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.warn("Periodic background work failed: ${t.message}", tag = "BgWorker")
            CrashReporter.recordNonFatal(context, "BgWorker.doWork", t)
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
                    .addOnCanceledListener {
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
