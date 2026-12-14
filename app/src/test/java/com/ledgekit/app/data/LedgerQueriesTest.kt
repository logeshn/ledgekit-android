package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LedgerQueriesTest {

    private val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val nowDate: LocalDate = LocalDate.of(2026, 12, 15)
    private val nowMillis: Long = nowDate.atTime(14, 0).atZone(zone).toInstant().toEpochMilli()

    private fun at(date: LocalDate, hour: Int = 10): Long =
        date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        id: Long,
        walletId: Long = 1L,
        toWalletId: Long? = null,
        categoryId: Long = 10L,
        type: String = TxType.EXPENSE,
        amount: Double,
        amountPaise: Long = Money.toPaise(amount),
        dateMillis: Long = nowMillis,
        isPaid: Boolean = true,
        title: String = "Tx $id"
    ) = TransactionEntity(
        id = id,
        walletId = walletId,
        toWalletId = toWalletId,
        categoryId = categoryId,
        type = type,
        amount = amount,
        amountPaise = amountPaise,
        title = title,
        dateMillis = dateMillis,
        isPaid = isPaid
    )

    @Test
    fun isCounted_excludesUnpaidAndFutureDatedPaidRows() {
        val paidToday = tx(1, amount = 100.0, dateMillis = nowMillis, isPaid = true)
        val unpaidToday = tx(2, amount = 100.0, dateMillis = nowMillis, isPaid = false)
        val paidTomorrow = tx(3, amount = 100.0, dateMillis = at(nowDate.plusDays(1), 0), isPaid = true)
        val endOfToday = tx(4, amount = 100.0, dateMillis = LedgerQueries.endOfDayMillis(nowMillis, zone), isPaid = true)

        assertTrue(LedgerQueries.isCounted(paidToday, nowMillis, zone))
        assertTrue(LedgerQueries.isCounted(endOfToday, nowMillis, zone))
        assertFalse(LedgerQueries.isCounted(unpaidToday, nowMillis, zone))
        assertFalse(LedgerQueries.isCounted(paidTomorrow, nowMillis, zone))
        assertTrue(LedgerQueries.isUpcoming(unpaidToday, nowMillis, zone))
        assertTrue(LedgerQueries.isUpcoming(paidTomorrow, nowMillis, zone))
    }

    @Test
    fun timeRanges_areHalfOpenStartInclusiveEndExclusive() {
        val monthRange = LedgerQueries.calendarMonth(YearMonth.of(2026, 12), zone)
        assertTrue(at(LocalDate.of(2026, 12, 1), 0) in monthRange)
        assertTrue(at(LocalDate.of(2026, 12, 31), 23) in monthRange)
        assertFalse(at(LocalDate.of(2027, 1, 1), 0) in monthRange)
        assertFalse(at(LocalDate.of(2026, 11, 30), 23) in monthRange)

        val rolling30 = LedgerQueries.rollingDays(30, nowMillis, zone)
        assertTrue(at(nowDate.minusDays(29), 0) in rolling30)
        assertFalse(at(nowDate.minusDays(30), 23) in rolling30)
        assertTrue(LedgerQueries.endOfDayMillis(nowMillis, zone) in rolling30)
        assertFalse(at(nowDate.plusDays(1), 0) in rolling30)
    }

    @Test
    fun aggregates_useExactPaiseAndExcludeDebtFromIncomeExpense() {
        val rows = listOf(
            // Disagreement between Double amount (999.0) and exact paise (12345 = ₹123.45)
            tx(1, type = TxType.EXPENSE, amount = 999.0, amountPaise = 12345L),
            tx(2, type = TxType.INCOME, amount = 500.0, amountPaise = 50000L),
            tx(3, type = TxType.LENT, amount = 200.0, amountPaise = 20000L),
            tx(4, type = TxType.BORROWED, amount = 150.0, amountPaise = 15000L),
            tx(5, type = TxType.TRANSFER, walletId = 1L, toWalletId = 2L, amount = 100.0, amountPaise = 10000L),
            // Unpaid & future rows must be ignored
            tx(6, type = TxType.EXPENSE, amount = 777.0, isPaid = false),
            tx(7, type = TxType.INCOME, amount = 888.0, dateMillis = at(nowDate.plusDays(2)), isPaid = true)
        )
        val range = LedgerQueries.currentCalendarMonth(nowMillis, zone)

        assertEquals(50000L, LedgerQueries.incomePaise(rows, range, nowMillis, zone))
        assertEquals(12345L, LedgerQueries.expensePaise(rows, range, nowMillis, zone))
        assertEquals(37655L, LedgerQueries.netPaise(rows, range, nowMillis, zone, includeDebt = false))
        assertEquals(-5000L, LedgerQueries.debtMovementPaise(rows, range, nowMillis, zone))
        assertEquals(32655L, LedgerQueries.netPaise(rows, range, nowMillis, zone, includeDebt = true))
    }

    @Test
    fun scopeTransactions_defaultsToPrimaryCurrencyAndHandlesIncomingTransfers() {
        val wallets = listOf(
            WalletEntity(id = 1L, name = "INR Main", currencySymbol = "₹", initialBalance = 0.0),
            WalletEntity(id = 2L, name = "INR Savings", currencySymbol = "₹", initialBalance = 0.0),
            WalletEntity(id = 3L, name = "USD Card", currencySymbol = "$", initialBalance = 0.0)
        )
        val rows = listOf(
            tx(1, walletId = 1L, amount = 100.0),
            tx(2, walletId = 3L, amount = 50.0),
            tx(3, walletId = 1L, toWalletId = 2L, type = TxType.TRANSFER, amount = 200.0)
        )

        val defaultScoped = LedgerQueries.scopeTransactions(rows, wallets, selectedWalletId = null)
        assertEquals(listOf(1L, 3L), defaultScoped.map { it.id })

        val wallet2WithTransfers = LedgerQueries.scopeTransactions(rows, wallets, selectedWalletId = 2L, includeIncomingTransfers = true)
        assertEquals(listOf(3L), wallet2WithTransfers.map { it.id })

        val wallet2NoIncoming = LedgerQueries.scopeTransactions(rows, wallets, selectedWalletId = 2L, includeIncomingTransfers = false)
        assertTrue(wallet2NoIncoming.isEmpty())
    }

    @Test
    fun fixedExpenseCategory_matchesRentAndBusinessCaseInsensitive() {
        assertTrue(LedgerQueries.isFixedExpenseCategory("House Rent", "Flat"))
        assertTrue(LedgerQueries.isFixedExpenseCategory("Personal", "Kulfi Business"))
        assertFalse(LedgerQueries.isFixedExpenseCategory("Food", "Restaurant"))
    }
}
