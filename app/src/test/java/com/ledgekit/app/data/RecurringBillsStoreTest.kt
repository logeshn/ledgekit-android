package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RecurringBillsStoreTest {

    @Test
    fun monthlyEquivalentNormalizesDifferentCycles() {
        val now = System.currentTimeMillis()
        val bills = listOf(
            RecurringBill(name = "Rent", amount = 12000.0, cycle = BillCycle.MONTHLY, nextDueMillis = now),
            RecurringBill(name = "Prime", amount = 1200.0, cycle = BillCycle.YEARLY, nextDueMillis = now),
            RecurringBill(name = "Paused", amount = 5000.0, cycle = BillCycle.MONTHLY, nextDueMillis = now, isActive = false)
        )
        assertEquals(12100.0, RecurringBillsStore.monthlyEquivalentTotal(bills), 0.1)
    }

    @Test
    fun collectDueAutoLogBillsLogsAndAdvancesNextDue() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dueMillis = cal.timeInMillis
        val nowMillis = dueMillis + 86_400_000L // 1 day later

        val bill = RecurringBill(
            id = "b1",
            name = "JioFiber",
            amount = 999.0,
            cycle = BillCycle.MONTHLY,
            tag = BillTag.BROADBAND,
            nextDueMillis = dueMillis,
            autoLogToLedger = true,
            walletId = 2L,
            categoryId = 5L
        )

        val result = RecurringBillsStore.collectDueAutoLogBills(listOf(bill), nowMillis)
        assertEquals(1, result.loggedTransactions.size)
        assertEquals(999.0, result.loggedTransactions.first().amount, 0.01)
        assertEquals(2L, result.loggedTransactions.first().walletId)
        assertTrue(result.updatedBills.first().nextDueMillis > nowMillis)
    }

    @Test
    fun evaluateDueBillAlertsFlagsOverdueAndUpcoming() {
        val now = System.currentTimeMillis()
        val overdue = RecurringBill(
            id = "o1",
            name = "Bike EMI",
            amount = 4500.0,
            nextDueMillis = now - 2 * 86_400_000L
        )
        val upcoming = RecurringBill(
            id = "u1",
            name = "Netflix",
            amount = 499.0,
            nextDueMillis = now + 1 * 86_400_000L,
            remindDaysBefore = 2
        )
        val alerts = RecurringBillsStore.evaluateDueBillAlerts(listOf(overdue, upcoming), now)
        assertEquals(2, alerts.size)
        assertEquals(SpendAlertSeverity.CRITICAL, alerts[0].severity)
        assertEquals(SpendAlertSeverity.INFO, alerts[1].severity)
    }

    @Test
    fun advanceDateMillis_preservesMonthEndAnchorAcrossFebruary() {
        val jan31 = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.JANUARY, 31, 9, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val feb = BillCycle.MONTHLY.advanceDateMillis(jan31, anchorDayOfMonth = 31)
        val mar = BillCycle.MONTHLY.advanceDateMillis(feb, anchorDayOfMonth = 31)
        val febCal = java.util.Calendar.getInstance().apply { timeInMillis = feb }
        val marCal = java.util.Calendar.getInstance().apply { timeInMillis = mar }
        assertEquals(28, febCal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(31, marCal.get(java.util.Calendar.DAY_OF_MONTH))
    }
}
