package com.ledgekit.app.data

import android.content.Context
import com.ledgekit.app.security.SecurePrefsHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID

enum class BillCycle(val label: String, val shortLabel: String, val monthlyFactor: Double) {
    WEEKLY("Weekly", "/wk", 4.333),
    MONTHLY("Monthly", "/mo", 1.0),
    QUARTERLY("Quarterly", "/qtr", 1.0 / 3.0),
    YEARLY("Yearly", "/yr", 1.0 / 12.0);

    fun advanceDateMillis(fromMillis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = fromMillis }
        when (this) {
            WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, 7)
            MONTHLY -> cal.add(Calendar.MONTH, 1)
            QUARTERLY -> cal.add(Calendar.MONTH, 3)
            YEARLY -> cal.add(Calendar.YEAR, 1)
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

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadBills(context: Context): List<RecurringBill> {
        val raw = SecurePrefsHelper.getString(prefs(context), KEY_BILLS, null) ?: return emptyList()
        return parseBillsJson(raw)
    }

    fun saveBills(context: Context, bills: List<RecurringBill>) {
        SecurePrefsHelper.putString(prefs(context), KEY_BILLS, serializeBillsJson(bills))
    }

    fun upsertBill(context: Context, bill: RecurringBill): List<RecurringBill> {
        val current = loadBills(context).toMutableList()
        val idx = current.indexOfFirst { it.id == bill.id }
        if (idx >= 0) current[idx] = bill else current.add(bill)
        val sorted = current.sortedBy { it.nextDueMillis }
        saveBills(context, sorted)
        return sorted
    }

    fun deleteBill(context: Context, billId: String): List<RecurringBill> {
        val updated = loadBills(context).filterNot { it.id == billId }
        saveBills(context, updated)
        return updated
    }

    fun daysUntilDue(bill: RecurringBill, nowMillis: Long = System.currentTimeMillis()): Int {
        val startToday = startOfDayMillis(nowMillis)
        val startDue = startOfDayMillis(bill.nextDueMillis)
        return ((startDue - startToday) / 86_400_000L).toInt()
    }

    fun monthlyEquivalentTotal(bills: List<RecurringBill>): Double {
        return bills.filter { it.isActive }.sumOf { it.amount * it.cycle.monthlyFactor }
    }

    fun markBillPaid(
        bill: RecurringBill,
        paidAtMillis: Long = System.currentTimeMillis()
    ): Pair<RecurringBill, TransactionEntity> {
        val nextDue = bill.cycle.advanceDateMillis(bill.nextDueMillis)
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
        val todayEnd = startOfDayMillis(nowMillis) + 86_399_999L
        val updatedList = mutableListOf<RecurringBill>()
        val createdTxs = mutableListOf<TransactionEntity>()
        val loggedNames = mutableListOf<String>()

        for (bill in bills) {
            if (!bill.isActive || !bill.autoLogToLedger || bill.amount <= 0.0) {
                updatedList.add(bill)
                continue
            }
            var current = bill
            var cyclesLogged = 0
            while (current.nextDueMillis <= todayEnd && cyclesLogged < 3) {
                val dueKey = startOfDayMillis(current.nextDueMillis)
                val txDate = current.nextDueMillis.coerceAtMost(nowMillis)
                val (advanced, tx) = markBillPaid(current, txDate)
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
                        message = "Amount: ₹${"%.0f".format(bill.amount)} (${bill.cycle.label}). Mark paid in Recurring Bills.",
                        severity = SpendAlertSeverity.CRITICAL
                    )
                )
            } else if (days == 0) {
                alerts.add(
                    SpendAlertItem(
                        id = "bill_today_${bill.id}",
                        title = "${bill.tag.emoji} ${bill.name} due today",
                        message = "Amount: ₹${"%.0f".format(bill.amount)} (${bill.cycle.label}).",
                        severity = SpendAlertSeverity.WARNING
                    )
                )
            } else if (days <= bill.remindDaysBefore) {
                alerts.add(
                    SpendAlertItem(
                        id = "bill_soon_${bill.id}",
                        title = "${bill.tag.emoji} ${bill.name} due in $days day${if (days == 1) "" else "s"}",
                        message = "Amount: ₹${"%.0f".format(bill.amount)} (${bill.cycle.label}).",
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
