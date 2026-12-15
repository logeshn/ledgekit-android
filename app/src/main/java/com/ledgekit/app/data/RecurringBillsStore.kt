package com.ledgekit.app.data

import android.content.Context
import androidx.room.withTransaction
import com.ledgekit.app.security.SecurePrefsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.temporal.ChronoUnit
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class BillCycle(val label: String, val shortLabel: String, val monthlyFactor: Double) {
    WEEKLY("Weekly", "/wk", 4.333),
    MONTHLY("Monthly", "/mo", 1.0),
    QUARTERLY("Quarterly", "/qtr", 1.0 / 3.0),
    YEARLY("Yearly", "/yr", 1.0 / 12.0);

    fun advanceDateMillis(fromMillis: Long, anchorDayOfMonth: Int? = null): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = fromMillis }
        val targetDay = (anchorDayOfMonth?.takeIf { it in 1..31 } ?: cal.get(Calendar.DAY_OF_MONTH))
        when (this) {
            WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
            MONTHLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 1)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            QUARTERLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, 3)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
            YEARLY -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, 1)
                cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(cal.getActualMaximum(Calendar.DAY_OF_MONTH)))
            }
        }
        return cal.timeInMillis
    }
}

enum class BillTag(val label: String, val emoji: String) {
    EMI("EMI / Loan", "🏦"),
    RENT("Rent", "🏠"),
    BROADBAND("Broadband", "🌐"),
    OTT("OTT / Media", "🎬"),
    MOBILE("Mobile", "📱"),
    ELECTRICITY("Electricity", "⚡"),
    INSURANCE("Insurance", "🛡️"),
    OTHER("Other Bill", "🧾")
}

data class RecurringBill(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val amount: Double,
    val cycle: BillCycle = BillCycle.MONTHLY,
    val tag: BillTag = BillTag.OTHER,
    val nextDueMillis: Long,
    val remindDaysBefore: Int = 2,
    val autoLogToLedger: Boolean = false,
    val walletId: Long = 1L,
    val categoryId: Long = 1L,
    val note: String = "",
    val isActive: Boolean = true,
    val lastPaidMillis: Long = 0L
)

data class AutoLogBillsResult(
    val updatedBills: List<RecurringBill>,
    val loggedTransactions: List<TransactionEntity>,
    val loggedBillNames: List<String>
)

object RecurringBillsStore {
    private const val PREFS_NAME = "ledgekit_recurring_bills_v1"
    private const val KEY_BILLS = "bills_json"
    private const val KEY_ROOM_MIGRATED = "room_migrated_v11"

    private val migrationMutex = Mutex()
    @Volatile
    private var migratedInProcess = false

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun RecurringBill.toEntity(): RecurringBillEntity = RecurringBillEntity(
        id = id,
        name = name,
        amount = amount,
        amountPaise = Money.toPaise(amount),
        cycle = cycle.name,
        tag = tag.name,
        nextDueMillis = nextDueMillis,
        remindDaysBefore = remindDaysBefore,
        autoLogToLedger = autoLogToLedger,
        walletId = walletId,
        categoryId = categoryId,
        note = note,
        isActive = isActive,
        lastPaidMillis = lastPaidMillis
    )

    private fun RecurringBillEntity.toDomain(): RecurringBill = RecurringBill(
        id = id,
        name = name,
        amount = amount,
        cycle = runCatching { BillCycle.valueOf(cycle) }.getOrDefault(BillCycle.MONTHLY),
        tag = runCatching { BillTag.valueOf(tag) }.getOrDefault(BillTag.OTHER),
        nextDueMillis = nextDueMillis,
        remindDaysBefore = remindDaysBefore,
        autoLogToLedger = autoLogToLedger,
        walletId = walletId,
        categoryId = categoryId,
        note = note,
        isActive = isActive,
        lastPaidMillis = lastPaidMillis
    )

    suspend fun ensureMigratedToRoomSuspend(context: Context) {
        if (migratedInProcess) return
        val appCtx = context.applicationContext
        migrationMutex.withLock {
            if (migratedInProcess) return
            withContext(Dispatchers.IO) {
                val p = prefs(appCtx)
                if (p.getBoolean(KEY_ROOM_MIGRATED, false)) {
                    migratedInProcess = true
                    return@withContext
                }
                val db = AppDatabase.getInstance(appCtx)
                val dao = db.secondaryDao()
                val legacyRaw = SecurePrefsHelper.getString(p, KEY_BILLS, null)
                if (!legacyRaw.isNullOrBlank() && dao.countRecurringBills() == 0) {
                    val legacyBills = parseBillsJson(legacyRaw)
                    if (legacyBills.isNotEmpty()) {
                        dao.upsertRecurringBills(legacyBills.map { it.toEntity() })
                    }
                }
                p.edit().putBoolean(KEY_ROOM_MIGRATED, true).remove(KEY_BILLS).apply()
                migratedInProcess = true
            }
        }
    }

    suspend fun loadBillsSuspend(context: Context): List<RecurringBill> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            AppDatabase.getInstance(appCtx).secondaryDao().getRecurringBills().map { it.toDomain() }
        }
    }

    suspend fun saveBillsSuspend(context: Context, bills: List<RecurringBill>) {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        withContext(Dispatchers.IO) {
            val db = AppDatabase.getInstance(appCtx)
            val dao = db.secondaryDao()
            db.withTransaction {
                dao.clearRecurringBills()
                if (bills.isNotEmpty()) {
                    dao.upsertRecurringBills(bills.map { it.toEntity() })
                }
            }
        }
    }

    suspend fun upsertBillSuspend(context: Context, bill: RecurringBill): List<RecurringBill> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            dao.upsertRecurringBill(bill.toEntity())
            dao.getRecurringBills().map { it.toDomain() }
        }
    }

    suspend fun deleteBillSuspend(context: Context, billId: String): List<RecurringBill> {
        val appCtx = context.applicationContext
        ensureMigratedToRoomSuspend(appCtx)
        return withContext(Dispatchers.IO) {
            val dao = AppDatabase.getInstance(appCtx).secondaryDao()
            dao.deleteRecurringBillById(billId)
            dao.getRecurringBills().map { it.toDomain() }
        }
    }

    fun daysUntilDue(bill: RecurringBill, nowMillis: Long = System.currentTimeMillis()): Int {
        val today = LedgerQueries.localDateOf(nowMillis)
        val due = LedgerQueries.localDateOf(bill.nextDueMillis)
        return ChronoUnit.DAYS.between(today, due).toInt()
    }

    fun monthlyEquivalentTotal(bills: List<RecurringBill>): Double {
        val totalPaise = bills.filter { it.isActive }.sumOf { Money.toPaise(it.amount * it.cycle.monthlyFactor) }
        return Money.fromPaise(totalPaise)
    }

    fun markBillPaid(
        bill: RecurringBill,
        paidAtMillis: Long = System.currentTimeMillis(),
        anchorDayOfMonth: Int? = null
    ): Pair<RecurringBill, TransactionEntity> {
        val nextDue = bill.cycle.advanceDateMillis(bill.nextDueMillis, anchorDayOfMonth)
        val updated = bill.copy(
            nextDueMillis = nextDue,
            lastPaidMillis = paidAtMillis
        )
        val tx = TransactionEntity(
            title = bill.name,
            amount = bill.amount,
            type = TxType.EXPENSE,
            categoryId = bill.categoryId,
            walletId = bill.walletId,
            dateMillis = paidAtMillis,
            note = buildString {
                append("Recurring ")
                append(bill.cycle.label)
                append(" • ")
                append(bill.tag.label)
                if (bill.note.isNotBlank()) {
                    append(" • ")
                    append(bill.note)
                }
            },
            isPaid = true
        )
        return updated to tx
    }

    /**
     * Collects all active bills configured with autoLogToLedger = true whose nextDueMillis <= today.
     * Advances each bill's nextDueMillis by one cycle per due occurrence (capped at 3 catch-up cycles
     * to prevent runaway loops if a very old date is entered) and returns TransactionEntity objects ready
     * to be persisted into Room.
     */
    fun collectDueAutoLogBills(
        bills: List<RecurringBill>,
        nowMillis: Long = System.currentTimeMillis()
    ): AutoLogBillsResult {
        val todayEnd = LedgerQueries.endOfDayMillis(nowMillis)
        val updatedList = mutableListOf<RecurringBill>()
        val createdTxs = mutableListOf<TransactionEntity>()
        val loggedNames = mutableListOf<String>()

        for (bill in bills) {
            if (!bill.isActive || !bill.autoLogToLedger || bill.amount <= 0.0) {
                updatedList.add(bill)
                continue
            }
            val anchorDay = Calendar.getInstance().apply { timeInMillis = bill.nextDueMillis }.get(Calendar.DAY_OF_MONTH)
            var current = bill
            var cyclesLogged = 0
            while (current.nextDueMillis <= todayEnd && cyclesLogged < 3) {
                val dueKey = startOfDayMillis(current.nextDueMillis)
                val txDate = current.nextDueMillis.coerceAtMost(nowMillis)
                val (advanced, tx) = markBillPaid(current, txDate, anchorDayOfMonth = anchorDay)
                current = advanced
                createdTxs.add(tx.copy(note = "${tx.note} (Auto-logged) [bill-ref:${bill.id}:$dueKey]"))
                loggedNames.add(bill.name)
                cyclesLogged++
            }
            updatedList.add(current)
        }
        return AutoLogBillsResult(
            updatedBills = updatedList.sortedBy { it.nextDueMillis },
            loggedTransactions = createdTxs,
            loggedBillNames = loggedNames
        )
    }

    fun evaluateDueBillAlerts(
        bills: List<RecurringBill>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<SpendAlertItem> {
        val alerts = mutableListOf<SpendAlertItem>()
        for (bill in bills) {
            if (!bill.isActive) continue
            val days = daysUntilDue(bill, nowMillis)
            if (days < 0) {
                val overdueDays = -days
                alerts.add(
                    SpendAlertItem(
                        id = "bill_overdue_${bill.id}",
                        title = "${bill.tag.emoji} ${bill.name} overdue ($overdueDays d)",
                        message = "Amount: ₹${String.format(Locale.US, "%.0f", bill.amount)} (${bill.cycle.label}). Mark paid in Recurring Bills.",
                        severity = SpendAlertSeverity.CRITICAL
                    )
                )
            } else if (days == 0) {
                alerts.add(
                    SpendAlertItem(
                        id = "bill_today_${bill.id}",
                        title = "${bill.tag.emoji} ${bill.name} due today",
                        message = "Amount: ₹${String.format(Locale.US, "%.0f", bill.amount)} (${bill.cycle.label}).",
                        severity = SpendAlertSeverity.WARNING
                    )
                )
            } else if (days <= bill.remindDaysBefore) {
                alerts.add(
                    SpendAlertItem(
                        id = "bill_soon_${bill.id}",
                        title = "${bill.tag.emoji} ${bill.name} due in $days day${if (days == 1) "" else "s"}",
                        message = "Amount: ₹${String.format(Locale.US, "%.0f", bill.amount)} (${bill.cycle.label}).",
                        severity = SpendAlertSeverity.INFO
                    )
                )
            }
        }
        return alerts
    }

    private fun startOfDayMillis(millis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    internal fun serializeBillsJson(bills: List<RecurringBill>): String {
        val arr = JSONArray()
        bills.forEach { b ->
            arr.put(
                JSONObject().apply {
                    put("id", b.id)
                    put("name", b.name)
                    put("amount", b.amount)
                    put("cycle", b.cycle.name)
                    put("tag", b.tag.name)
                    put("nextDueMillis", b.nextDueMillis)
                    put("remindDaysBefore", b.remindDaysBefore)
                    put("autoLogToLedger", b.autoLogToLedger)
                    put("walletId", b.walletId)
                    put("categoryId", b.categoryId)
                    put("note", b.note)
                    put("isActive", b.isActive)
                    put("lastPaidMillis", b.lastPaidMillis)
                }
            )
        }
        return arr.toString()
    }

    internal fun parseBillsJson(raw: String): List<RecurringBill> {
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val cycle = BillCycle.entries.firstOrNull { it.name == o.optString("cycle") } ?: BillCycle.MONTHLY
                    val tag = BillTag.entries.firstOrNull { it.name == o.optString("tag") } ?: BillTag.OTHER
                    add(
                        RecurringBill(
                            id = o.optString("id", UUID.randomUUID().toString()),
                            name = o.optString("name", "Bill"),
                            amount = o.optDouble("amount", 0.0),
                            cycle = cycle,
                            tag = tag,
                            nextDueMillis = o.optLong("nextDueMillis", System.currentTimeMillis()),
                            remindDaysBefore = o.optInt("remindDaysBefore", 2),
                            autoLogToLedger = o.optBoolean("autoLogToLedger", false),
                            walletId = o.optLong("walletId", 1L),
                            categoryId = o.optLong("categoryId", 1L),
                            note = o.optString("note", ""),
                            isActive = o.optBoolean("isActive", true),
                            lastPaidMillis = o.optLong("lastPaidMillis", 0L)
                        )
                    )
                }
            }.sortedBy { it.nextDueMillis }
        }.getOrDefault(emptyList())
    }
}
